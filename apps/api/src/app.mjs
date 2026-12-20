// DDI API — modular monolith application layer (spec 17).
// One process, strict module sections below; modules communicate through the
// store + domain events (outbox), never by reaching into each other's state
// transitions. Transport (server.mjs) is a thin wrapper around handle().
//
// AUTH NOTE: this foundation build uses a development identity header
// (X-Demo-User-Id) so the slice runs without an IdP. It is refused unless
// DDI_DEV_AUTH=1. Production must terminate OIDC bearer tokens (ADR-005,
// spec 9.1/14.1) and derive identity from the validated token only.
import { createHash } from 'node:crypto';
import { createStore, id, nowIso, recordEvent, notify } from './store.mjs';
import { DomainError, transition, sumLines, evaluateCargoEligibility,
  evaluateCandidate, hasPermission, visibleLanguages, toMinor, fromMinor,
  percentOf, subtractMoney, addMoney, DRIVER_EARNING_RATE_PERCENT, PLATFORM_FEE_PERCENT } from './domain.mjs';

export function createApp({ devAuth = process.env.DDI_DEV_AUTH === '1' } = {}) {
  const db = createStore();

  const err = (status, code, message, details = {}) =>
    ({ status, body: { error: { code, message, details }, meta: { request_id: id() } } });
  const ok = (status, data) => ({ status, body: { data, meta: { request_id: id() } } });

  function authenticate(headers) {
    if (!devAuth) throw new DomainError('AUTH_NOT_CONFIGURED',
      'OIDC provider not configured (ADR-005). Dev auth is disabled.', 401);
    const user = db.users.get(headers['x-demo-user-id'] ?? '');
    if (!user || user.status !== 'ACTIVE') throw new DomainError('UNAUTHENTICATED', 'Missing or invalid identity.', 401);
    return user;
  }
  const membershipsOf = userId => db.memberships.filter(m => m.user_id === userId && m.status === 'ACTIVE');
  function requireOrgContext(user, headers, permission) {
    const orgId = headers['x-organization-id'];
    const m = membershipsOf(user.id).find(x => x.organization_id === orgId);
    if (!m) throw new DomainError('FORBIDDEN', 'No active membership in the requested organization context.', 403);
    if (permission && !hasPermission(m.role, permission)) {
      throw new DomainError('FORBIDDEN', `Role ${m.role} lacks permission ${permission}.`, 403);
    }
    return { org: db.organizations.get(orgId), membership: m };
  }
  function requirePlatform(user, permission = 'platform.read') {
    if (!user.platform_role || !hasPermission(user.platform_role, permission)) {
      throw new DomainError('FORBIDDEN', 'Platform Owner/Operator role required.', 403);
    }
  }
  function idempotent(user, scope, headers, body, fn) {
    const key = headers['idempotency-key'];
    if (!key) throw new DomainError('IDEMPOTENCY_KEY_REQUIRED',
      `Idempotency-Key header is required for ${scope}.`, 400);
    const mapKey = `${user.id}:${scope}:${key}`;
    const hash = createHash('sha256').update(JSON.stringify(body ?? {})).digest('hex');
    const prior = db.idempotency.get(mapKey);
    if (prior) {
      if (prior.request_hash !== hash) throw new DomainError('IDEMPOTENCY_CONFLICT',
        'Idempotency key was already used with a different request body.', 409);
      return prior.response; // replay returns the original outcome (spec 9.8)
    }
    const response = fn();
    db.idempotency.set(mapKey, { request_hash: hash, response, created_at: nowIso() });
    return response;
  }
  const orderVisible = (user, order) => order.customer_user_id === user.id ||
    membershipsOf(user.id).some(m => m.organization_id === order.organization_id) || !!user.platform_role;
  const shipmentVisible = (user, s) => s.customer_user_id === user.id ||
    membershipsOf(user.id).some(m => m.organization_id === s.organization_id) || !!user.platform_role;
  const driverOf = user => [...db.drivers.values()].find(d => d.user_id === user.id);

  async function handle(method, rawPath, headers = {}, body = {}) {
    const path = rawPath.split('?')[0].replace(/\/$/, '') || '/';
    const seg = path.split('/').filter(Boolean); // ['api','v1',...]
    try {
      if (path === '/health') return ok(200, { status: 'ok', service: 'ddi-api', version: '0.1.0' });
      if (seg[0] !== 'api' || seg[1] !== 'v1') return err(404, 'NOT_FOUND', 'Unknown route.');
      const r = seg.slice(2);
      const user = authenticate(headers);

      // ---- Identity & workspace resolution (SH-GEN-001, spec 3.4) ----
      if (method === 'GET' && r[0] === 'me') return ok(200, { user, memberships: membershipsOf(user.id) });
      if (method === 'GET' && r[0] === 'workspaces') {
        const ws = [];
        if (membershipsOf(user.id).length) ws.push({ type: 'services', organizations: membershipsOf(user.id).map(m => m.organization_id) });
        if (driverOf(user)) ws.push({ type: 'driver', driver_id: driverOf(user).id });
        ws.push({ type: 'customer' });
        if (user.platform_role) ws.push({ type: 'platform', role: user.platform_role });
        return ok(200, ws);
      }

      // ---- Marketplace: services (SO-005 / CU-003) ----
      if (method === 'GET' && r[0] === 'services' && !r[1]) {
        // Bookable search excludes unpublished/paused/suspended (CU-003).
        return ok(200, [...db.services.values()].filter(s => s.status === 'PUBLISHED'));
      }
      if (method === 'POST' && r[0] === 'services' && !r[1]) {
        const { org } = requireOrgContext(user, headers, 'service.create');
        if (org.status !== 'VERIFIED') throw new DomainError('PROVIDER_NOT_VERIFIED', 'Unverified organizations cannot publish restricted services.', 422);
        const service = { id: id(), organization_id: org.id, status: 'DRAFT', version: 1, ...body };
        db.services.set(service.id, service);
        recordEvent(db, { actorId: user.id, tenantId: org.tenant_id, action: 'service.create', resourceType: 'service', resourceId: service.id, eventType: 'service.created' });
        return ok(201, service);
      }
      if (method === 'POST' && r[0] === 'services' && ['publish', 'pause'].includes(r[2])) {
        const { org } = requireOrgContext(user, headers, 'service.publish');
        const s = db.services.get(r[1]);
        if (!s || s.organization_id !== org.id) return err(404, 'NOT_FOUND', 'Service not found.');
        s.status = r[2] === 'publish' ? 'PUBLISHED' : 'PAUSED'; s.version++;
        recordEvent(db, { actorId: user.id, tenantId: org.tenant_id, action: `service.${r[2]}`, resourceType: 'service', resourceId: s.id, eventType: `service.${r[2] === 'publish' ? 'published' : 'paused'}` });
        return ok(200, s);
      }

      // ---- Cargo & orders (CU-005, J-003) ----
      if (method === 'POST' && r[0] === 'cargo') {
        const service = body.service_id ? db.services.get(body.service_id) : null;
        const assessment = evaluateCargoEligibility(body, service);
        const cargo = { id: id(), customer_user_id: user.id, ...body, assessment, created_at: nowIso() };
        db.cargo.set(cargo.id, cargo);
        recordEvent(db, { actorId: user.id, action: 'cargo.create', resourceType: 'cargo', resourceId: cargo.id, eventType: 'cargo.created' });
        return ok(201, cargo);
      }
      if (method === 'POST' && r[0] === 'orders' && !r[1]) {
        const cargo = db.cargo.get(body.cargo_id);
        if (!cargo || cargo.customer_user_id !== user.id) return err(404, 'NOT_FOUND', 'Cargo not found.');
        const service = db.services.get(body.service_id ?? cargo.service_id);
        if (!service || service.status !== 'PUBLISHED') throw new DomainError('SERVICE_NOT_BOOKABLE', 'Service is not published/bookable.', 422);
        const assessment = evaluateCargoEligibility(cargo, service);
        if (!assessment.eligible) throw new DomainError('CARGO_INELIGIBLE', 'Cargo failed eligibility validation.', 422, { reasons: assessment.reasons, rule_version: assessment.rule_version });
        const order = { id: id(), cargo_id: cargo.id, service_id: service.id,
          organization_id: service.organization_id, customer_user_id: user.id,
          status: 'DRAFT', currency_code: body.currency_code ?? service.currency_code,
          version: 1, history: [], created_at: nowIso() };
        transition('order', order, 'SUBMITTED', user.id);
        transition('order', order, 'AWAITING_QUOTE', user.id);
        db.orders.set(order.id, order);
        recordEvent(db, { actorId: user.id, action: 'order.submit', resourceType: 'order', resourceId: order.id, eventType: 'order.submitted' });
        return ok(201, order);
      }
      if (method === 'GET' && r[0] === 'orders' && !r[1]) {
        return ok(200, [...db.orders.values()].filter(o => orderVisible(user, o)));
      }
      if (method === 'GET' && r[0] === 'orders' && r[1] && !r[2]) {
        const o = db.orders.get(r[1]);
        if (!o || !orderVisible(user, o)) return err(404, 'NOT_FOUND', 'Order not found.');
        return ok(200, { ...o, quotes: [...db.quotes.values()].filter(q => q.order_id === o.id) });
      }

      // ---- Quotations & booking (SO-012, CU-006/007, J-004) ----
      if (method === 'POST' && r[0] === 'orders' && r[2] === 'quotes') {
        const { org } = requireOrgContext(user, headers, 'pricing.create');
        const order = db.orders.get(r[1]);
        if (!order || order.organization_id !== org.id) return err(404, 'NOT_FOUND', 'Order not found.');
        if (!['AWAITING_QUOTE', 'QUOTED'].includes(order.status)) throw new DomainError('STATE_CONFLICT', `Cannot quote an order in ${order.status}.`, 409);
        const version = [...db.quotes.values()].filter(q => q.order_id === order.id).length + 1;
        const quote = { id: id(), order_id: order.id, organization_id: org.id, version,
          status: 'ISSUED', currency_code: body.currency_code ?? order.currency_code,
          lines: body.lines ?? [], assumptions: body.assumptions ?? [], exclusions: body.exclusions ?? [],
          valid_until: body.valid_until ?? new Date(Date.now() + 864e5).toISOString(),
          total_amount: sumLines(body.lines ?? []), pricing_rule_version: 'pricing/2026-12-20.1', created_at: nowIso() };
        db.quotes.set(quote.id, quote); // immutable snapshot; revisions are new versions
        if (order.status === 'AWAITING_QUOTE') transition('order', order, 'QUOTED', user.id);
        recordEvent(db, { actorId: user.id, tenantId: org.tenant_id, action: 'quote.issue', resourceType: 'quote', resourceId: quote.id, eventType: 'quote.issued' });
        notify(db, order.customer_user_id, 'QUOTE', 'quote', quote.id, `Quote ${quote.total_amount} ${quote.currency_code} issued.`);
        return ok(201, quote);
      }
      if (method === 'POST' && r[0] === 'quotes' && r[2] === 'accept') {
        return idempotent(user, 'quote.accept', headers, { quote_id: r[1], ...body }, () => {
          const quote = db.quotes.get(r[1]);
          const order = quote && db.orders.get(quote.order_id);
          if (!quote || !order || order.customer_user_id !== user.id) return err(404, 'NOT_FOUND', 'Quote not found.');
          if (quote.status !== 'ISSUED') throw new DomainError('STATE_CONFLICT', `Quote is ${quote.status}.`, 409);
          if (new Date(quote.valid_until) < new Date()) { transition('quote', quote, 'EXPIRED', user.id); throw new DomainError('QUOTE_EXPIRED', 'Quote has expired; request a revised quote.', 422); }
          transition('quote', quote, 'ACCEPTED', user.id);
          transition('order', order, 'CONFIRMED', user.id, 'Quote accepted');
          const booking = { id: id(), order_id: order.id, quote_id: quote.id, status: 'CONFIRMED', confirmed_at: nowIso() };
          db.bookings.set(booking.id, booking);
          const cargo = db.cargo.get(order.cargo_id);
          const org = db.organizations.get(order.organization_id);
          const shipment = { id: id(), tenant_id: org.tenant_id, organization_id: org.id,
            order_id: order.id, customer_user_id: user.id, status: 'CREATED', version: 1, history: [],
            origin: cargo?.pickup ?? null, destination: cargo?.destination ?? null, created_at: nowIso() };
          transition('shipment', shipment, 'VALIDATED', user.id);
          transition('shipment', shipment, 'READY_FOR_ASSIGNMENT', user.id);
          db.shipments.set(shipment.id, shipment);
          const job = { id: id(), shipment_id: shipment.id, organization_id: org.id,
            status: 'CREATED', version: 1, history: [], cargo_weight_kg: cargo?.assessment?.total_weight_kg ?? 0 };
          db.deliveryJobs.set(job.id, job);
          recordEvent(db, { actorId: user.id, tenantId: org.tenant_id, action: 'booking.confirm', resourceType: 'booking', resourceId: booking.id, eventType: 'booking.confirmed' });
          recordEvent(db, { actorId: user.id, tenantId: org.tenant_id, action: 'shipment.create', resourceType: 'shipment', resourceId: shipment.id, eventType: 'shipment.created' });
          return ok(201, { booking, order, shipment, delivery_job: job });
        });
      }

      // ---- Shipments (SO-006 / CU-009) ----
      if (method === 'GET' && r[0] === 'shipments' && !r[1]) {
        return ok(200, [...db.shipments.values()].filter(s => shipmentVisible(user, s)));
      }
      if (method === 'GET' && r[0] === 'shipments' && r[1]) {
        const s = db.shipments.get(r[1]);
        if (!s || !shipmentVisible(user, s)) return err(404, 'NOT_FOUND', 'Shipment not found.'); // no existence leak cross-tenant
        return ok(200, { ...s, tracking_events: db.trackingEvents.filter(t => t.shipment_id === s.id),
          delivery_attempts: db.deliveryAttempts.filter(a => a.shipment_id === s.id) });
      }

      // ---- Dispatch (SO-008, J-005) ----
      if (method === 'GET' && r[0] === 'delivery-jobs' && r[1] === 'unassigned') {
        const { org } = requireOrgContext(user, headers, 'dispatch.read');
        return ok(200, [...db.deliveryJobs.values()].filter(j => j.organization_id === org.id && j.status === 'CREATED'));
      }
      if (method === 'POST' && r[0] === 'delivery-jobs' && r[2] === 'evaluate') {
        const { org } = requireOrgContext(user, headers, 'dispatch.evaluate');
        const job = db.deliveryJobs.get(r[1]);
        if (!job || job.organization_id !== org.id) return err(404, 'NOT_FOUND', 'Delivery job not found.');
        const candidates = [];
        for (const driver of db.drivers.values()) for (const vehicle of db.vehicles.values()) {
          if (driver.organization_id !== org.id || vehicle.organization_id !== org.id) continue;
          candidates.push({ driver_id: driver.id, driver_name: driver.name, vehicle_id: vehicle.id,
            registration: vehicle.registration,
            ...evaluateCandidate({ driver, vehicle, cargoWeightKg: job.cargo_weight_kg }) });
        }
        return ok(200, { job_id: job.id, rule_set_version: 'dispatch/2026-12-20.1', candidates });
      }
      if (method === 'POST' && r[0] === 'delivery-jobs' && r[2] === 'assignments') {
        const { org } = requireOrgContext(user, headers, 'dispatch.assignment.create');
        return idempotent(user, 'assignment.create', headers, { job_id: r[1], ...body }, () => {
          const job = db.deliveryJobs.get(r[1]);
          if (!job || job.organization_id !== org.id) return err(404, 'NOT_FOUND', 'Delivery job not found.');
          const active = [...db.assignments.values()].some(a => a.delivery_job_id === job.id &&
            ['RESERVED', 'ACCEPTED', 'ACTIVE'].includes(a.status));
          if (active) throw new DomainError('ASSIGNMENT_CONFLICT', 'Job already has an active/reserved assignment.', 409);
          const driver = db.drivers.get(body.driver_id); const vehicle = db.vehicles.get(body.vehicle_id);
          const verdict = evaluateCandidate({ driver, vehicle, cargoWeightKg: job.cargo_weight_kg });
          if (!verdict.eligible) throw new DomainError('CANDIDATE_INELIGIBLE',
            'Driver/vehicle pair fails hard eligibility constraints.', 422, { exclusions: verdict.exclusions });
          const assignment = { id: id(), delivery_job_id: job.id, driver_id: driver.id, vehicle_id: vehicle.id,
            organization_id: org.id, status: 'PROPOSED', version: 1, history: [],
            offer_expires_at: body.offer_expires_at ?? new Date(Date.now() + 15 * 6e4).toISOString(),
            decision_reason: body.decision_reason ?? 'Manual dispatch', rule_set_version: 'dispatch/2026-12-20.1' };
          transition('assignment', assignment, 'RESERVED', user.id);
          db.assignments.set(assignment.id, assignment);
          transition('deliveryJob', job, 'OFFERED', user.id);
          const shipment = db.shipments.get(job.shipment_id);
          if (shipment?.status === 'READY_FOR_ASSIGNMENT') transition('shipment', shipment, 'ASSIGNED', user.id);
          recordEvent(db, { actorId: user.id, tenantId: org.tenant_id, action: 'assignment.offer', resourceType: 'assignment', resourceId: assignment.id, eventType: 'assignment.offered' });
          notify(db, driver.user_id, 'ASSIGNMENT', 'assignment', assignment.id, 'New delivery job offer.');
          return ok(201, assignment);
        });
      }

      // ---- Driver execution (DR-001..013, J-006/J-007) ----
      if (method === 'GET' && r[0] === 'drivers' && r[1] === 'me' && r[2] === 'assignments') {
        const driver = driverOf(user);
        if (!driver) return err(403, 'FORBIDDEN', 'No driver profile for this user.');
        return ok(200, [...db.assignments.values()].filter(a => a.driver_id === driver.id)
          .map(a => ({ ...a, job: db.deliveryJobs.get(a.delivery_job_id),
            shipment: db.shipments.get(db.deliveryJobs.get(a.delivery_job_id)?.shipment_id) })));
      }
      if (method === 'PATCH' && r[0] === 'drivers' && r[1] === 'me' && r[2] === 'availability') {
        const driver = driverOf(user);
        if (!driver) return err(403, 'FORBIDDEN', 'No driver profile for this user.');
        if (!['ONLINE', 'OFFLINE', 'BREAK'].includes(body.availability)) throw new DomainError('VALIDATION', 'availability must be ONLINE, OFFLINE or BREAK.', 400);
        driver.availability = body.availability;
        return ok(200, driver);
      }
      if (method === 'POST' && r[0] === 'assignments' && ['accept', 'reject'].includes(r[2])) {
        const driver = driverOf(user);
        const a = db.assignments.get(r[1]);
        if (!driver || !a || a.driver_id !== driver.id) return err(404, 'NOT_FOUND', 'Assignment not found.');
        const job = db.deliveryJobs.get(a.delivery_job_id);
        if (r[2] === 'accept') {
          if (a.status !== 'RESERVED') throw new DomainError('STATE_CONFLICT', `Offer is ${a.status}.`, 409);
          if (new Date(a.offer_expires_at) < new Date()) {
            transition('assignment', a, 'EXPIRED', user.id);
            if (job.status === 'OFFERED') transition('deliveryJob', job, 'EXPIRED', user.id), transition('deliveryJob', job, 'CREATED', user.id);
            throw new DomainError('OFFER_EXPIRED', 'This offer has expired and is no longer available.', 422);
          }
          transition('assignment', a, 'ACCEPTED', user.id);
          transition('deliveryJob', job, 'ACCEPTED', user.id);
        } else {
          transition('assignment', a, 'DECLINED', user.id, body.reason ?? '');
          if (job.status === 'OFFERED') { transition('deliveryJob', job, 'REJECTED', user.id); transition('deliveryJob', job, 'CREATED', user.id); }
          const shipment = db.shipments.get(job.shipment_id);
          if (shipment?.status === 'ASSIGNED') transition('shipment', shipment, 'READY_FOR_ASSIGNMENT', user.id);
        }
        recordEvent(db, { actorId: user.id, action: `assignment.${r[2]}`, resourceType: 'assignment', resourceId: a.id, eventType: `assignment.${r[2] === 'accept' ? 'accepted' : 'declined'}` });
        return ok(200, a);
      }
      const assignedJobForDriver = jobId => {
        const driver = driverOf(user); const job = db.deliveryJobs.get(jobId);
        const a = [...db.assignments.values()].find(x => x.delivery_job_id === jobId &&
          ['ACCEPTED', 'ACTIVE'].includes(x.status));
        if (!driver || !job || !a || a.driver_id !== driver.id) return null;
        return { driver, job, assignment: a, shipment: db.shipments.get(job.shipment_id) };
      };
      if (method === 'POST' && r[0] === 'delivery-jobs' && r[2] === 'pickup-confirmation') {
        return idempotent(user, 'pickup.confirm', headers, { job_id: r[1], ...body }, () => {
          const ctx = assignedJobForDriver(r[1]);
          if (!ctx) return err(404, 'NOT_FOUND', 'Assigned job not found.');
          if (ctx.job.status === 'ACCEPTED') transition('deliveryJob', ctx.job, 'IN_PROGRESS', user.id);
          if (ctx.assignment.status === 'ACCEPTED') transition('assignment', ctx.assignment, 'ACTIVE', user.id);
          if (ctx.shipment.status === 'ASSIGNED') transition('shipment', ctx.shipment, 'PICKUP_EN_ROUTE', user.id);
          transition('shipment', ctx.shipment, 'PICKED_UP', user.id);
          transition('shipment', ctx.shipment, 'IN_TRANSIT', user.id);
          db.trackingEvents.push({ id: id(), shipment_id: ctx.shipment.id, driver_id: ctx.driver.id,
            event_type: 'PICKED_UP', recorded_at: body.client_recorded_at ?? nowIso(), received_at: nowIso() });
          recordEvent(db, { actorId: user.id, action: 'pickup.confirm', resourceType: 'shipment', resourceId: ctx.shipment.id, eventType: 'shipment.picked_up' });
          notify(db, ctx.shipment.customer_user_id, 'SHIPMENT', 'shipment', ctx.shipment.id, 'Your cargo was picked up.');
          return ok(200, { job: ctx.job, shipment: ctx.shipment });
        });
      }
      if (method === 'POST' && r[0] === 'delivery-jobs' && r[2] === 'proof-of-delivery') {
        return idempotent(user, 'pod.submit', headers, { job_id: r[1], ...body }, () => {
          const ctx = assignedJobForDriver(r[1]);
          if (!ctx) return err(404, 'NOT_FOUND', 'Assigned job not found.');
          if (!body.recipient_name || !body.verification_method) throw new DomainError('POD_EVIDENCE_REQUIRED',
            'POD requires recipient_name and a verification_method (OTP/SIGNATURE/PHOTO).', 422);
          if (ctx.shipment.status === 'IN_TRANSIT') transition('shipment', ctx.shipment, 'DELIVERY_EN_ROUTE', user.id);
          transition('shipment', ctx.shipment, 'DELIVERED', user.id);
          transition('deliveryJob', ctx.job, 'COMPLETED', user.id);
          transition('assignment', ctx.assignment, 'COMPLETED', user.id);
          const pod = { id: id(), delivery_job_id: ctx.job.id, shipment_id: ctx.shipment.id,
            status: 'ACCEPTED', recipient_name: body.recipient_name,
            verification_method: body.verification_method, condition_code: body.condition_code ?? 'RECEIVED_IN_GOOD_CONDITION',
            evidence_document_ids: body.evidence_document_ids ?? [], submitted_at: nowIso() }; // append-only evidence
          db.proofsOfDelivery.set(pod.id, pod);
          const order = db.orders.get(ctx.shipment.order_id);
          if (order?.status === 'CONFIRMED') transition('order', order, 'IN_PROGRESS', user.id);
          if (order?.status === 'IN_PROGRESS') transition('order', order, 'COMPLETED', user.id);
          const commerceOrder = db.commerceOrders.get(ctx.shipment.commerce_order_id);
          if (commerceOrder?.status === 'HANDED_TO_CARRIER') transition('commerceOrder', commerceOrder, 'DELIVERED', user.id);
          // Driver earning (v1.2 Sec. 41.1/41.3): posted once per job on POD,
          // 70% of the accepted quote total (commerce total as fallback).
          let earning = [...db.driverEarnings.values()].find(e => e.delivery_job_id === ctx.job.id);
          if (!earning) {
            const booking = [...db.bookings.values()].find(b => b.order_id === ctx.shipment.order_id);
            const quote = db.quotes.get(booking?.quote_id);
            const gross = quote?.total_amount ?? commerceOrder?.total_amount ?? '0.00';
            earning = { id: id(), driver_id: ctx.driver.id, driver_user_id: ctx.driver.user_id,
              organization_id: ctx.assignment.organization_id, delivery_job_id: ctx.job.id,
              assignment_id: ctx.assignment.id, shipment_id: ctx.shipment.id,
              gross_amount: gross, rate_percent: DRIVER_EARNING_RATE_PERCENT,
              amount: percentOf(gross, DRIVER_EARNING_RATE_PERCENT),
              currency_code: quote?.currency_code ?? commerceOrder?.currency_code ?? 'DZD',
              status: 'PENDING_PAYOUT', payout_status: 'PENDING', created_at: nowIso() };
            db.driverEarnings.set(earning.id, earning);
            recordEvent(db, { actorId: user.id, action: 'driver.earning.post', resourceType: 'driver_earning', resourceId: earning.id, eventType: 'driver.earning_posted' });
            notify(db, ctx.driver.user_id, 'EARNING', 'driver_earning', earning.id,
              `Earning posted: ${earning.amount} ${earning.currency_code} (pending payout).`);
          }
          recordEvent(db, { actorId: user.id, action: 'pod.submit', resourceType: 'proof_of_delivery', resourceId: pod.id, eventType: 'proof_of_delivery.submitted' });
          recordEvent(db, { actorId: user.id, action: 'shipment.deliver', resourceType: 'shipment', resourceId: ctx.shipment.id, eventType: 'shipment.delivered' });
          notify(db, ctx.shipment.customer_user_id, 'SHIPMENT', 'shipment', ctx.shipment.id, 'Delivered. Proof of delivery is available.');
          return ok(201, { proof_of_delivery: pod, shipment: ctx.shipment, job: ctx.job, earning });
        });
      }
      if (method === 'POST' && r[0] === 'delivery-jobs' && r[2] === 'delivery-failure') {
        const ctx = assignedJobForDriver(r[1]);
        if (!ctx) return err(404, 'NOT_FOUND', 'Assigned job not found.');
        if (ctx.shipment.status === 'IN_TRANSIT') transition('shipment', ctx.shipment, 'DELIVERY_EN_ROUTE', user.id);
        transition('shipment', ctx.shipment, 'DELIVERY_FAILED', user.id, body.reason_code ?? '');
        const attempt = { id: id(), delivery_job_id: ctx.job.id, shipment_id: ctx.shipment.id,
          attempt_no: db.deliveryAttempts.filter(a => a.delivery_job_id === ctx.job.id).length + 1,
          outcome: 'FAILED', reason_code: body.reason_code ?? 'RECIPIENT_UNAVAILABLE', attempted_at: nowIso() };
        db.deliveryAttempts.push(attempt); // failed != delivered; retry/return is explicit (J-007)
        recordEvent(db, { actorId: user.id, action: 'delivery.failure', resourceType: 'shipment', resourceId: ctx.shipment.id, eventType: 'shipment.delivery_failed' });
        return ok(201, { attempt, shipment: ctx.shipment, next_actions: ['RETRY', 'RESCHEDULE', 'RETURN', 'REASSIGN'] });
      }
      if (method === 'POST' && r[0] === 'tracking' && r[1] === 'events') {
        const driver = driverOf(user);
        if (!driver) return err(403, 'FORBIDDEN', 'Driver profile required.');
        const accepted = [];
        for (const e of body.events ?? []) {
          const shipment = db.shipments.get(e.shipment_id);
          const active = [...db.assignments.values()].some(a => a.driver_id === driver.id &&
            db.deliveryJobs.get(a.delivery_job_id)?.shipment_id === e.shipment_id &&
            ['ACCEPTED', 'ACTIVE'].includes(a.status));
          if (!shipment || !active) continue; // tracking only inside authorized job window (spec 12)
          const ev = { id: id(), shipment_id: e.shipment_id, driver_id: driver.id, event_type: 'LOCATION',
            latitude: e.latitude, longitude: e.longitude, recorded_at: e.recorded_at ?? nowIso(), received_at: nowIso() };
          db.trackingEvents.push(ev); accepted.push(ev.id);
        }
        return ok(202, { accepted: accepted.length, rejected: (body.events ?? []).length - accepted.length });
      }
      // Offline sync (spec 13, DR-013): per-operation results, server-authoritative.
      if (method === 'POST' && r[0] === 'sync' && r[1] === 'operations') {
        const results = [];
        for (const op of body.operations ?? []) {
          const subHeaders = { ...headers, 'idempotency-key': op.client_operation_id };
          const route = { PICKUP_CONFIRMATION: 'pickup-confirmation', PROOF_OF_DELIVERY: 'proof-of-delivery' }[op.type];
          if (!route || !op.client_operation_id) { results.push({ client_operation_id: op.client_operation_id ?? null, status: 'REJECTED', code: 'UNKNOWN_OPERATION' }); continue; }
          const res = await handle('POST', `/api/v1/delivery-jobs/${op.delivery_job_id}/${route}`, subHeaders, op.payload ?? {});
          results.push({ client_operation_id: op.client_operation_id,
            status: res.status < 300 ? 'ACCEPTED' : (res.body.error?.code === 'STATE_CONFLICT' ? 'CONFLICT' : 'REJECTED'),
            http_status: res.status, code: res.body.error?.code ?? null });
        }
        return ok(200, { results });
      }

      // ---- Devices, notifications, messaging (shared services) ----
      if (method === 'POST' && r[0] === 'devices') {
        const device = { id: id(), user_id: user.id, platform: body.platform ?? 'ANDROID',
          push_token_ref: body.push_token ? 'stored-securely' : null, registered_at: nowIso() };
        db.devices.set(device.id, device);
        recordEvent(db, { actorId: user.id, action: 'device.register', resourceType: 'device', resourceId: device.id, eventType: 'device.registered' });
        return ok(201, device);
      }
      if (method === 'GET' && r[0] === 'notifications') {
        return ok(200, db.notifications.filter(n => n.user_id === user.id));
      }
      if (method === 'POST' && r[0] === 'messages') {
        const msg = { id: id(), context_type: body.context_type, context_id: body.context_id,
          sender_id: user.id, body: String(body.body ?? '').slice(0, 4000), sent_at: nowIso() };
        db.messages.push(msg);
        return ok(201, msg);
      }
      if (method === 'GET' && r[0] === 'messages') {
        const q = new URLSearchParams(rawPath.split('?')[1] ?? '');
        return ok(200, db.messages.filter(m => m.context_id === q.get('context_id')));
      }

      // ---- Finance & subscriptions (SO-013, spec 30.5; no fund custody) ----
      if (method === 'POST' && r[0] === 'payment-intents') {
        return idempotent(user, 'payment.create', headers, body, () => {
          const order = db.orders.get(body.order_id);
          if (!order || order.customer_user_id !== user.id) return err(404, 'NOT_FOUND', 'Order not found.');
          const intent = { id: id(), order_id: order.id, provider_key: 'ADAPTER_NOT_CONFIGURED',
            status: 'REQUIRES_ACTION', amount: body.amount, currency_code: order.currency_code,
            note: 'External provider adapter boundary; DDI does not custody funds (spec 2).' };
          db.paymentIntents.set(intent.id, intent);
          return ok(201, intent);
        });
      }
      if (method === 'GET' && r[0] === 'subscriptions' && r[1] === 'plans') return ok(200, [...db.plans.values()]);
      if (method === 'POST' && r[0] === 'subscriptions' && r[1] === 'play-purchases' && r[2] === 'verify') {
        if (!db.featureFlags.get('play_billing')?.enabled) throw new DomainError('FEATURE_DISABLED',
          'Play Billing is disabled until PH-7 policy review (OQ-P2-02) and Platform Owner enablement.', 422);
        throw new DomainError('NOT_CONFIGURED', 'Play Developer API verification adapter not configured.', 503);
      }
      if (method === 'GET' && r[0] === 'entitlements' && r[1] === 'me') {
        const orgId = headers['x-organization-id'];
        const sub = [...db.subscriptions.values()].find(s => s.organization_id === orgId && s.status === 'ACTIVE');
        const plan = db.plans.get(sub?.plan_id ?? 'plan-starter');
        return ok(200, { plan: plan.name, entitlements: plan.entitlements, subscription_status: sub?.status ?? 'FREE_TIER' });
      }


      // ---- v1.2 Part III: languages, discovery, Product Owners, Customer Buyers ----
      if (method === 'GET' && r[0] === 'config' && r[1] === 'languages') {
        const market = db.markets.get(new URLSearchParams(rawPath.split('?')[1] ?? '').get('market') ?? 'DZ');
        return ok(200, { market: market?.country_code ?? null,
          languages: visibleLanguages(market?.locales ?? ['en']) });
      }
      if (method === 'GET' && r[0] === 'discovery' && r[1] === 'search') {
        if (!db.featureFlags.get('commerce')?.enabled) return ok(200, { items: [], services: [...db.services.values()].filter(x => x.status === 'PUBLISHED') });
        return ok(200, {
          items: [...db.catalogItems.values()].filter(i => i.status === 'PUBLISHED')
            .map(i => ({ ...i, available: (db.inventory.get(i.id)?.quantity_on_hand ?? 0) - (db.inventory.get(i.id)?.quantity_reserved ?? 0) })),
          services: [...db.services.values()].filter(x => x.status === 'PUBLISHED') });
      }
      if (method === 'GET' && r[0] === 'merchant' && r[1] === 'storefront') {
        const { org } = requireOrgContext(user, headers, 'catalog.read');
        return ok(200, [...db.storefronts.values()].find(x => x.organization_id === org.id) ?? null);
      }
      if (method === 'POST' && r[0] === 'merchant' && r[1] === 'catalog' && r[2] === 'items' && !r[3]) {
        const { org } = requireOrgContext(user, headers, 'catalog.create');
        const item = { id: id(), organization_id: org.id, status: 'DRAFT', kind: body.kind ?? 'PRODUCT',
          name: body.name, price: body.price, currency_code: body.currency_code ?? 'DZD', version: 1 };
        if (!item.name || !item.price) throw new DomainError('VALIDATION', 'name and price (decimal string) are required.', 400);
        toMinor(item.price); // validates decimal-string money
        db.catalogItems.set(item.id, item);
        db.inventory.set(item.id, { catalog_item_id: item.id, organization_id: org.id,
          quantity_on_hand: 0, quantity_reserved: 0, low_stock_threshold: 5 });
        recordEvent(db, { actorId: user.id, tenantId: org.tenant_id, action: 'catalog.item.create', resourceType: 'catalog_item', resourceId: item.id, eventType: 'catalog.item.created' });
        return ok(201, item);
      }
      if (method === 'POST' && r[0] === 'merchant' && r[1] === 'catalog' && r[4] === 'publish') {
        const { org } = requireOrgContext(user, headers, 'catalog.publish');
        const item = db.catalogItems.get(r[3]);
        if (!item || item.organization_id !== org.id) return err(404, 'NOT_FOUND', 'Catalog item not found.');
        transition('catalogItem', item, 'PUBLISHED', user.id);
        recordEvent(db, { actorId: user.id, tenantId: org.tenant_id, action: 'catalog.item.publish', resourceType: 'catalog_item', resourceId: item.id, eventType: 'catalog.item.published' });
        return ok(200, item);
      }
      if (method === 'GET' && r[0] === 'merchant' && r[1] === 'inventory') {
        const { org } = requireOrgContext(user, headers, 'inventory.read');
        return ok(200, [...db.inventory.values()].filter(i => i.organization_id === org.id)
          .map(i => ({ ...i, item_name: db.catalogItems.get(i.catalog_item_id)?.name,
            available: i.quantity_on_hand - i.quantity_reserved,
            low_stock: i.quantity_on_hand - i.quantity_reserved <= i.low_stock_threshold })));
      }
      if (method === 'POST' && r[0] === 'merchant' && r[1] === 'inventory' && r[2] === 'adjustments') {
        const { org } = requireOrgContext(user, headers, 'inventory.adjust');
        const inv = db.inventory.get(body.catalog_item_id);
        if (!inv || inv.organization_id !== org.id) return err(404, 'NOT_FOUND', 'Inventory record not found.');
        const delta = Number(body.delta);
        if (!Number.isInteger(delta) || delta === 0) throw new DomainError('VALIDATION', 'delta must be a non-zero integer.', 400);
        if (inv.quantity_on_hand + delta < inv.quantity_reserved) throw new DomainError('INSUFFICIENT_STOCK', 'Adjustment would go below reserved quantity.', 422);
        inv.quantity_on_hand += delta;
        // Stock changes are movements, never silent overwrites (Sec. 42.6).
        const movement = { id: id(), catalog_item_id: inv.catalog_item_id, organization_id: org.id,
          delta, reason: body.reason ?? 'ADJUSTMENT', actor_id: user.id, at: nowIso() };
        db.stockMovements.push(movement);
        recordEvent(db, { actorId: user.id, tenantId: org.tenant_id, action: 'inventory.adjust', resourceType: 'inventory', resourceId: inv.catalog_item_id, eventType: 'inventory.stock_adjusted' });
        return ok(201, { inventory: inv, movement });
      }
      if (method === 'POST' && r[0] === 'customer' && r[1] === 'carts' && !r[2]) {
        const cart = { id: id(), customer_user_id: user.id, items: [], status: 'CART_CREATED', created_at: nowIso() };
        db.carts.set(cart.id, cart);
        return ok(201, cart);
      }
      if (method === 'POST' && r[0] === 'customer' && r[1] === 'carts' && r[3] === 'items') {
        const cart = db.carts.get(r[2]);
        if (!cart || cart.customer_user_id !== user.id) return err(404, 'NOT_FOUND', 'Cart not found.');
        const item = db.catalogItems.get(body.catalog_item_id);
        if (!item || item.status !== 'PUBLISHED') throw new DomainError('ITEM_NOT_AVAILABLE', 'Item is not published/available.', 422);
        const qty = Number(body.quantity ?? 1);
        const inv = db.inventory.get(item.id);
        if (!Number.isInteger(qty) || qty <= 0 || (inv.quantity_on_hand - inv.quantity_reserved) < qty) {
          throw new DomainError('INSUFFICIENT_STOCK', 'Requested quantity is not available.', 422);
        }
        cart.items.push({ catalog_item_id: item.id, name: item.name, quantity: qty,
          unit_price: item.price, organization_id: item.organization_id });
        return ok(201, cart);
      }
      if (method === 'POST' && r[0] === 'customer' && r[1] === 'checkout-sessions') {
        return idempotent(user, 'checkout.create', headers, body, () => {
          const cart = db.carts.get(body.cart_id);
          if (!cart || cart.customer_user_id !== user.id || !cart.items.length) return err(404, 'NOT_FOUND', 'Cart not found or empty.');
          const orgId = cart.items[0].organization_id;
          if (cart.items.some(i => i.organization_id !== orgId)) throw new DomainError('MULTI_MERCHANT_CART', 'One checkout per merchant in this release; split the cart.', 422);
          for (const line of cart.items) { // reserve stock atomically (Sec. 44.3)
            const inv = db.inventory.get(line.catalog_item_id);
            if (inv.quantity_on_hand - inv.quantity_reserved < line.quantity) throw new DomainError('INSUFFICIENT_STOCK', `Insufficient stock for ${line.name}.`, 422);
          }
          // Promotion (Sec. 42.1): validate coupon before any stock moves.
          let coupon = null;
          if (body.coupon_code) {
            coupon = [...db.coupons.values()].find(c => c.organization_id === orgId &&
              c.code.toUpperCase() === String(body.coupon_code).toUpperCase());
            if (!coupon || coupon.status !== 'ACTIVE') throw new DomainError('COUPON_INVALID', 'Coupon is not valid for this merchant.', 422);
            if (coupon.expires_at && new Date(coupon.expires_at) < new Date()) throw new DomainError('COUPON_EXPIRED', 'Coupon has expired.', 422);
            if (coupon.max_redemptions != null && coupon.redemptions >= coupon.max_redemptions) throw new DomainError('COUPON_EXHAUSTED', 'Coupon redemption limit reached.', 422);
          }
          let subtotal = 0n;
          for (const line of cart.items) {
            db.inventory.get(line.catalog_item_id).quantity_reserved += line.quantity;
            subtotal += toMinor(line.unit_price) * BigInt(line.quantity);
          }
          const subtotalAmount = fromMinor(subtotal);
          const discountAmount = coupon ? percentOf(subtotalAmount, coupon.percent_off) : '0.00';
          if (coupon) coupon.redemptions++;
          const order = { id: id(), customer_user_id: user.id, organization_id: orgId,
            items: cart.items, status: 'ORDER_PENDING',
            subtotal_amount: subtotalAmount, discount_amount: discountAmount,
            coupon_code: coupon?.code ?? null, coupon_id: coupon?.id ?? null,
            total_amount: subtractMoney(subtotalAmount, discountAmount),
            currency_code: 'DZD', delivery_address: body.delivery_address ?? null,
            version: 1, history: [], created_at: nowIso() };
          db.commerceOrders.set(order.id, order);
          cart.status = 'CHECKOUT_STARTED';
          const intent = { id: id(), order_id: order.id, provider_key: 'ADAPTER_NOT_CONFIGURED',
            status: 'REQUIRES_ACTION', amount: order.total_amount, currency_code: 'DZD',
            note: 'External provider; no card data in DDI (Sec. 43.6).' };
          db.paymentIntents.set(intent.id, intent);
          recordEvent(db, { actorId: user.id, action: 'commerce.order.create', resourceType: 'commerce_order', resourceId: order.id, eventType: 'order.created' });
          return ok(201, { order, payment_intent: intent });
        });
      }
      if (method === 'GET' && r[0] === 'customer' && r[1] === 'orders') {
        return ok(200, [...db.commerceOrders.values()].filter(o => o.customer_user_id === user.id));
      }
      if (method === 'GET' && r[0] === 'merchant' && r[1] === 'orders' && !r[2]) {
        const { org } = requireOrgContext(user, headers, 'merchant.orders.read');
        return ok(200, [...db.commerceOrders.values()].filter(o => o.organization_id === org.id));
      }
      if (method === 'POST' && r[0] === 'merchant' && r[1] === 'orders' && ['accept','reject','ready','fulfill'].includes(r[3])) {
        const { org } = requireOrgContext(user, headers, 'merchant.orders.manage');
        const order = db.commerceOrders.get(r[2]);
        if (!order || order.organization_id !== org.id) return err(404, 'NOT_FOUND', 'Order not found.');
        if (r[3] === 'accept') transition('commerceOrder', order, 'ACCEPTED', user.id);
        if (r[3] === 'reject') {
          transition('commerceOrder', order, 'REJECTED', user.id, body.reason ?? '');
          for (const line of order.items) db.inventory.get(line.catalog_item_id).quantity_reserved -= line.quantity;
        }
        if (r[3] === 'ready') {
          if (order.status === 'ACCEPTED') transition('commerceOrder', order, 'PREPARING', user.id);
          transition('commerceOrder', order, 'READY_FOR_HANDOFF', user.id);
        }
        let shipment = null, job = null;
        if (r[3] === 'fulfill') {
          transition('commerceOrder', order, 'HANDED_TO_CARRIER', user.id);
          for (const line of order.items) { // reservation -> stock out, as movements
            const inv = db.inventory.get(line.catalog_item_id);
            inv.quantity_reserved -= line.quantity; inv.quantity_on_hand -= line.quantity;
            db.stockMovements.push({ id: id(), catalog_item_id: line.catalog_item_id, organization_id: org.id,
              delta: -line.quantity, reason: 'FULFILLMENT_HANDOFF', actor_id: user.id, at: nowIso() });
          }
          shipment = { id: id(), tenant_id: org.tenant_id, organization_id: org.id,
            commerce_order_id: order.id, customer_user_id: order.customer_user_id,
            status: 'CREATED', version: 1, history: [],
            origin: { address: 'Atlas Market warehouse' }, destination: { address: order.delivery_address }, created_at: nowIso() };
          transition('shipment', shipment, 'VALIDATED', user.id);
          transition('shipment', shipment, 'READY_FOR_ASSIGNMENT', user.id);
          db.shipments.set(shipment.id, shipment);
          job = { id: id(), shipment_id: shipment.id, organization_id: org.id, status: 'CREATED',
            version: 1, history: [], cargo_weight_kg: order.items.reduce((s, i) => s + i.quantity, 0) };
          db.deliveryJobs.set(job.id, job);
          order.shipment_id = shipment.id;
        }
        recordEvent(db, { actorId: user.id, tenantId: org.tenant_id, action: `merchant.order.${r[3]}`, resourceType: 'commerce_order', resourceId: order.id, eventType: `order.${r[3] === 'ready' ? 'ready_for_handoff' : r[3] + 'ed'}` });
        notify(db, order.customer_user_id, 'ORDER', 'commerce_order', order.id, `Order ${order.status}.`);
        return ok(200, { order, shipment, delivery_job: job });
      }


      // ---- Driver earnings, inspections, incidents (v1.2 Sec. 41) ----
      if (method === 'GET' && r[0] === 'driver' && r[1] === 'earnings') {
        const driver = driverOf(user);
        if (!driver) return err(403, 'FORBIDDEN', 'No driver profile for this user.');
        const earnings = [...db.driverEarnings.values()].filter(e => e.driver_id === driver.id);
        const sum = list => list.reduce((acc, e) => addMoney(acc, e.amount), '0.00');
        return ok(200, { driver_id: driver.id, earnings, summary: {
          currency_code: earnings[0]?.currency_code ?? 'DZD', count: earnings.length,
          total_earned: sum(earnings),
          pending_payout: sum(earnings.filter(e => e.payout_status === 'PENDING')),
          paid_out: sum(earnings.filter(e => e.payout_status === 'PAID')),
          rate_percent: DRIVER_EARNING_RATE_PERCENT } });
      }
      if (method === 'POST' && r[0] === 'driver' && r[1] === 'inspections') {
        const driver = driverOf(user);
        if (!driver) return err(403, 'FORBIDDEN', 'No driver profile for this user.');
        const vehicle = db.vehicles.get(body.vehicle_id);
        if (!vehicle || vehicle.organization_id !== driver.organization_id) return err(404, 'NOT_FOUND', 'Vehicle not found.');
        const defects = Array.isArray(body.defects) ? body.defects : [];
        for (const d of defects) if (!['CRITICAL', 'MAJOR', 'MINOR'].includes(d.severity)) {
          throw new DomainError('VALIDATION', 'Defect severity must be CRITICAL, MAJOR or MINOR.', 400);
        }
        const critical = defects.filter(d => d.severity === 'CRITICAL');
        const result = critical.length ? 'FAILED' : (defects.length ? 'PASSED_WITH_DEFECTS' : 'PASSED');
        const inspection = { id: id(), driver_id: driver.id, vehicle_id: vehicle.id,
          organization_id: driver.organization_id, checklist: body.checklist ?? {},
          defects, result, odometer_km: body.odometer_km ?? null, created_at: nowIso() };
        db.vehicleInspections.push(inspection);
        // Critical defect blocks dispatch until a passing re-inspection (Sec. 41.1).
        vehicle.status = critical.length ? 'BLOCKED' : 'AVAILABLE';
        vehicle.last_inspection_id = inspection.id;
        recordEvent(db, { actorId: user.id, action: 'vehicle.inspection.submit', resourceType: 'vehicle_inspection', resourceId: inspection.id, eventType: 'vehicle.inspection_submitted' });
        if (critical.length) for (const m of db.memberships.filter(m => m.organization_id === vehicle.organization_id && ['ORG_OWNER', 'FLEET_MANAGER', 'DISPATCHER'].includes(m.role))) {
          notify(db, m.user_id, 'VEHICLE', 'vehicle', vehicle.id, `Vehicle ${vehicle.registration} BLOCKED by critical inspection defect.`);
        }
        return ok(201, { inspection, vehicle: { id: vehicle.id, registration: vehicle.registration, status: vehicle.status } });
      }
      if (method === 'GET' && r[0] === 'driver' && r[1] === 'inspections') {
        const driver = driverOf(user);
        if (!driver) return err(403, 'FORBIDDEN', 'No driver profile for this user.');
        const mine = db.vehicleInspections.filter(i => i.driver_id === driver.id);
        if (r[2] === 'latest') return ok(200, mine.at(-1) ?? null);
        return ok(200, mine);
      }
      if (method === 'POST' && r[0] === 'assignments' && r[2] === 'incidents') {
        const driver = driverOf(user);
        const a = db.assignments.get(r[1]);
        if (!driver || !a || a.driver_id !== driver.id) return err(404, 'NOT_FOUND', 'Assignment not found.');
        if (!body.type || !body.description) throw new DomainError('VALIDATION', 'type and description are required.', 400);
        const incident = { id: id(), assignment_id: a.id, delivery_job_id: a.delivery_job_id,
          driver_id: driver.id, organization_id: a.organization_id, type: body.type,
          severity: body.severity ?? 'MEDIUM', description: String(body.description).slice(0, 2000),
          status: 'OPEN', created_at: nowIso() };
        db.incidents.set(incident.id, incident);
        recordEvent(db, { actorId: user.id, action: 'incident.report', resourceType: 'incident', resourceId: incident.id, eventType: 'incident.reported' });
        for (const m of db.memberships.filter(m => m.organization_id === a.organization_id && ['ORG_OWNER', 'DISPATCHER', 'OPS_MANAGER'].includes(m.role))) {
          notify(db, m.user_id, 'INCIDENT', 'incident', incident.id, `Incident (${incident.type}) reported on assignment.`);
        }
        return ok(201, incident);
      }
      if (method === 'GET' && r[0] === 'incidents') {
        const { org } = requireOrgContext(user, headers, 'incident.read');
        return ok(200, [...db.incidents.values()].filter(i => i.organization_id === org.id));
      }

      // ---- Customer addresses, support, reviews, refunds (v1.2 Sec. 43) ----
      const ownCommerceOrder = oid => {
        const o = db.commerceOrders.get(oid);
        return o && o.customer_user_id === user.id ? o : null;
      };
      if (r[0] === 'customer' && r[1] === 'addresses') {
        if (method === 'GET' && !r[2]) return ok(200,
          [...db.savedAddresses.values()].filter(a => a.customer_user_id === user.id));
        if (method === 'POST' && !r[2]) {
          if (!body.line || !body.city) throw new DomainError('VALIDATION', 'line and city are required.', 400);
          const address = { id: id(), customer_user_id: user.id, label: body.label ?? 'Home',
            line: body.line, city: body.city, country_code: body.country_code ?? 'DZ',
            is_default: !!body.is_default, created_at: nowIso() };
          if (address.is_default) for (const a of db.savedAddresses.values()) {
            if (a.customer_user_id === user.id) a.is_default = false;
          }
          db.savedAddresses.set(address.id, address);
          recordEvent(db, { actorId: user.id, action: 'customer.address.create', resourceType: 'saved_address', resourceId: address.id, eventType: 'customer.address_saved' });
          return ok(201, address);
        }
        const address = db.savedAddresses.get(r[2]);
        if (!address || address.customer_user_id !== user.id) return err(404, 'NOT_FOUND', 'Address not found.');
        if (method === 'PATCH') {
          for (const k of ['label', 'line', 'city', 'country_code']) if (k in body) address[k] = body[k];
          if (body.is_default) { for (const a of db.savedAddresses.values()) if (a.customer_user_id === user.id) a.is_default = false; address.is_default = true; }
          return ok(200, address);
        }
        if (method === 'DELETE') { db.savedAddresses.delete(address.id); return ok(200, { deleted: true, id: address.id }); }
      }
      if (method === 'POST' && r[0] === 'customer' && r[1] === 'orders' && r[3] === 'support-cases') {
        const commerce = ownCommerceOrder(r[2]);
        const logistics = db.orders.get(r[2]);
        const ownLogistics = logistics && logistics.customer_user_id === user.id ? logistics : null;
        if (!commerce && !ownLogistics) return err(404, 'NOT_FOUND', 'Order not found.');
        if (!body.subject || !body.message) throw new DomainError('VALIDATION', 'subject and message are required.', 400);
        const supportCase = { id: id(), customer_user_id: user.id,
          order_id: r[2], order_kind: commerce ? 'COMMERCE' : 'LOGISTICS',
          organization_id: (commerce ?? ownLogistics).organization_id,
          subject: body.subject, message: String(body.message).slice(0, 4000),
          status: 'OPEN', version: 1, history: [], created_at: nowIso() };
        db.supportCases.set(supportCase.id, supportCase);
        recordEvent(db, { actorId: user.id, action: 'support.case.open', resourceType: 'support_case', resourceId: supportCase.id, eventType: 'support.case_opened' });
        for (const m of db.memberships.filter(m => m.organization_id === supportCase.organization_id && m.role === 'ORG_OWNER')) {
          notify(db, m.user_id, 'SUPPORT', 'support_case', supportCase.id, `Support case: ${supportCase.subject}`);
        }
        return ok(201, supportCase);
      }
      if (method === 'GET' && r[0] === 'customer' && r[1] === 'support-cases') {
        return ok(200, [...db.supportCases.values()].filter(c => c.customer_user_id === user.id));
      }
      if (method === 'POST' && r[0] === 'customer' && r[1] === 'orders' && r[3] === 'reviews') {
        const rating = Number(body.rating);
        if (!Number.isInteger(rating) || rating < 1 || rating > 5) throw new DomainError('VALIDATION', 'rating must be an integer 1-5.', 400);
        const commerce = ownCommerceOrder(r[2]);
        const shipment = db.shipments.get(r[2]);
        const ownShipment = shipment && shipment.customer_user_id === user.id ? shipment : null;
        const logistics = db.orders.get(r[2]);
        const ownLogistics = logistics && logistics.customer_user_id === user.id ? logistics : null;
        if (!commerce && !ownShipment && !ownLogistics) return err(404, 'NOT_FOUND', 'Order not found.');
        const delivered = commerce?.status === 'DELIVERED' || ownShipment?.status === 'DELIVERED' ||
          (ownLogistics && [...db.shipments.values()].some(s => s.order_id === ownLogistics.id && s.status === 'DELIVERED'));
        if (!delivered) throw new DomainError('REVIEW_NOT_ELIGIBLE', 'Reviews require a delivered order/shipment.', 422);
        if ([...db.reviews.values()].some(x => x.customer_user_id === user.id && x.order_id === r[2])) {
          throw new DomainError('REVIEW_EXISTS', 'You already reviewed this order.', 409);
        }
        const review = { id: id(), customer_user_id: user.id, order_id: r[2],
          organization_id: (commerce ?? ownShipment ?? ownLogistics).organization_id,
          rating, comment: String(body.comment ?? '').slice(0, 2000), status: 'PUBLISHED', created_at: nowIso() };
        db.reviews.set(review.id, review);
        recordEvent(db, { actorId: user.id, action: 'review.submit', resourceType: 'review', resourceId: review.id, eventType: 'review.submitted' });
        return ok(201, review);
      }
      if (method === 'POST' && r[0] === 'customer' && r[1] === 'orders' && r[3] === 'refund-requests') {
        const order = ownCommerceOrder(r[2]);
        if (!order) return err(404, 'NOT_FOUND', 'Order not found.');
        const eligible = ['ORDER_PENDING', 'ACCEPTED', 'PREPARING', 'READY_FOR_HANDOFF',
          'HANDED_TO_CARRIER', 'DELIVERED', 'DISPUTED', 'RETURN_REQUESTED'];
        if (!eligible.includes(order.status)) throw new DomainError('REFUND_NOT_ELIGIBLE', `Order in ${order.status} cannot be refunded.`, 422);
        if ([...db.refundRequests.values()].some(x => x.order_id === order.id && x.status === 'REQUESTED')) {
          throw new DomainError('REFUND_ALREADY_REQUESTED', 'An open refund request already exists for this order.', 409);
        }
        const amount = body.amount ?? order.total_amount;
        if (toMinor(amount) <= 0n || toMinor(amount) > toMinor(order.total_amount)) {
          throw new DomainError('VALIDATION', 'Refund amount must be positive and not exceed the order total.', 400);
        }
        const request = { id: id(), order_id: order.id, customer_user_id: user.id,
          organization_id: order.organization_id, amount, currency_code: order.currency_code,
          reason: body.reason ?? '', status: 'REQUESTED', version: 1, history: [],
          order_status_before: order.status, created_at: nowIso() };
        db.refundRequests.set(request.id, request);
        // Delivered orders move to return flow; handed-off orders to dispute (Sec. 42.3).
        if (order.status === 'DELIVERED') transition('commerceOrder', order, 'RETURN_REQUESTED', user.id, 'Refund requested');
        else if (order.status === 'HANDED_TO_CARRIER') transition('commerceOrder', order, 'DISPUTED', user.id, 'Refund requested');
        recordEvent(db, { actorId: user.id, action: 'refund.request', resourceType: 'refund_request', resourceId: request.id, eventType: 'refund.requested' });
        for (const m of db.memberships.filter(m => m.organization_id === order.organization_id && m.role === 'ORG_OWNER')) {
          notify(db, m.user_id, 'REFUND', 'refund_request', request.id, `Refund requested: ${amount} ${order.currency_code}.`);
        }
        return ok(201, { refund_request: request, order });
      }
      if (method === 'GET' && r[0] === 'merchant' && r[1] === 'refund-requests') {
        const { org } = requireOrgContext(user, headers, 'merchant.refunds.read');
        return ok(200, [...db.refundRequests.values()].filter(x => x.organization_id === org.id));
      }
      if (method === 'POST' && r[0] === 'merchant' && r[1] === 'refund-requests' && r[3] === 'decision') {
        const { org } = requireOrgContext(user, headers, 'merchant.refunds.decide');
        const request = db.refundRequests.get(r[2]);
        if (!request || request.organization_id !== org.id) return err(404, 'NOT_FOUND', 'Refund request not found.');
        if (!['APPROVED', 'REJECTED'].includes(body.decision)) throw new DomainError('VALIDATION', 'decision must be APPROVED or REJECTED.', 400);
        const order = db.commerceOrders.get(request.order_id);
        transition('refundRequest', request, body.decision, user.id, body.reason ?? '');
        request.decided_by = user.id; request.decided_at = nowIso();
        let adjustment = null;
        if (body.decision === 'APPROVED') {
          // Release held stock reservation for pre-handoff orders.
          if (['ORDER_PENDING', 'ACCEPTED', 'PREPARING', 'READY_FOR_HANDOFF'].includes(request.order_status_before)) {
            for (const line of order.items) db.inventory.get(line.catalog_item_id).quantity_reserved -= line.quantity;
          }
          transition('commerceOrder', order, 'REFUNDED', user.id, 'Refund approved');
          // Immutable ledger-style correction; provider executes the money move (Sec. 42.7).
          adjustment = { id: id(), type: 'REFUND', organization_id: org.id, order_id: order.id,
            refund_request_id: request.id, customer_user_id: request.customer_user_id,
            amount: `-${request.amount}`, currency_code: request.currency_code, created_at: nowIso() };
          db.ledgerAdjustments.push(adjustment);
        } else if (order.status !== request.order_status_before) {
          transition('commerceOrder', order, request.order_status_before, user.id, 'Refund rejected');
        }
        recordEvent(db, { actorId: user.id, tenantId: org.tenant_id, action: 'refund.decision', resourceType: 'refund_request', resourceId: request.id, eventType: body.decision === 'APPROVED' ? 'refund.approved' : 'refund.rejected' });
        notify(db, request.customer_user_id, 'REFUND', 'refund_request', request.id,
          body.decision === 'APPROVED' ? `Refund approved: ${request.amount} ${request.currency_code}.` : 'Refund request rejected.');
        return ok(200, { refund_request: request, order, ledger_adjustment: adjustment });
      }

      // ---- Merchant settlements & promotions (v1.2 Sec. 42.1/42.4) ----
      if (method === 'GET' && r[0] === 'merchant' && r[1] === 'finance' && r[2] === 'settlements') {
        const { org } = requireOrgContext(user, headers, 'merchant.finance.read');
        const rows = [...db.commerceOrders.values()]
          .filter(o => o.organization_id === org.id && ['HANDED_TO_CARRIER', 'DELIVERED'].includes(o.status))
          .map(o => { const fee = percentOf(o.total_amount, PLATFORM_FEE_PERCENT);
            return { order_id: o.id, status: o.status, gross_amount: o.total_amount,
              platform_fee_percent: PLATFORM_FEE_PERCENT, platform_fee: fee,
              net_amount: subtractMoney(o.total_amount, fee), currency_code: o.currency_code }; });
        const sum = (list, k) => list.reduce((acc, x) => addMoney(acc, x[k]), '0.00');
        return ok(200, { organization_id: org.id, settlements: rows, summary: {
          currency_code: rows[0]?.currency_code ?? 'DZD', order_count: rows.length,
          gross_amount: sum(rows, 'gross_amount'), platform_fees: sum(rows, 'platform_fee'),
          net_amount: sum(rows, 'net_amount'),
          refund_adjustments: db.ledgerAdjustments.filter(a => a.organization_id === org.id) } });
      }
      if (method === 'POST' && r[0] === 'merchant' && r[1] === 'coupons') {
        const { org } = requireOrgContext(user, headers, 'merchant.promotions.manage');
        const percent = Number(body.percent_off);
        if (!body.code || !Number.isInteger(percent) || percent < 1 || percent > 90) {
          throw new DomainError('VALIDATION', 'code and integer percent_off (1-90) are required.', 400);
        }
        if ([...db.coupons.values()].some(c => c.organization_id === org.id &&
            c.code.toUpperCase() === String(body.code).toUpperCase())) {
          throw new DomainError('COUPON_EXISTS', 'A coupon with this code already exists for your organization.', 409);
        }
        const coupon = { id: id(), organization_id: org.id, code: String(body.code).toUpperCase(),
          percent_off: percent, status: 'ACTIVE', redemptions: 0,
          max_redemptions: body.max_redemptions ?? null,
          expires_at: body.expires_at ?? null, created_at: nowIso() };
        db.coupons.set(coupon.id, coupon);
        recordEvent(db, { actorId: user.id, tenantId: org.tenant_id, action: 'promotion.coupon.create', resourceType: 'coupon', resourceId: coupon.id, eventType: 'promotion.activated' });
        return ok(201, coupon);
      }
      if (method === 'GET' && r[0] === 'merchant' && r[1] === 'coupons') {
        const { org } = requireOrgContext(user, headers, 'merchant.promotions.read');
        return ok(200, [...db.coupons.values()].filter(c => c.organization_id === org.id));
      }

      // ---- Platform Owner Development Environment (PA-001..005 + lifecycle) ----
      if (r[0] === 'platform') {
        requirePlatform(user, method === 'GET' ? 'platform.read' : 'platform.*');
        if (method === 'GET' && r[1] === 'overview') {
          return ok(200, {
            counts: { organizations: db.organizations.size, users: db.users.size, services: db.services.size,
              orders: db.orders.size, shipments: db.shipments.size, delivery_jobs: db.deliveryJobs.size,
              drivers: db.drivers.size, vehicles: db.vehicles.size, devices: db.devices.size },
            outbox: { total: db.outboxEvents.length, unpublished: db.outboxEvents.filter(e => !e.published_at).length },
            audit_events: db.auditLogs.length,
            feature_flags: [...db.featureFlags.values()], markets: [...db.markets.values()],
            config: db.platformConfig,
            verification_queue: [...db.verificationCases.values()].filter(c => c.status === 'PENDING'),
            lifecycle: { phase: 'PH-1 foundation (vertical slice)', spec: 'DDI-TS-001 v1.1.0-draft',
              environments: ['dev', 'staging', 'production'], maintenance_mode: db.platformConfig.maintenance_mode },
          });
        }
        if (method === 'GET' && r[1] === 'audit') return ok(200, db.auditLogs.slice(-200));
        if (method === 'GET' && r[1] === 'outbox') return ok(200, db.outboxEvents.slice(-200));
        if (method === 'PATCH' && r[1] === 'feature-flags' && r[2]) {
          const flag = db.featureFlags.get(r[2]);
          if (!flag) return err(404, 'NOT_FOUND', 'Feature flag not found.');
          flag.enabled = !!body.enabled; flag.version++; flag.updated_at = nowIso();
          recordEvent(db, { actorId: user.id, action: 'platform.flag.update', resourceType: 'feature_flag', resourceId: flag.key, eventType: 'platform.flag_changed' });
          return ok(200, flag);
        }
        if (method === 'PATCH' && r[1] === 'markets' && r[2]) {
          const market = db.markets.get(r[2]);
          if (!market) return err(404, 'NOT_FOUND', 'Market not found.');
          market.enabled = !!body.enabled; market.version++;
          recordEvent(db, { actorId: user.id, action: 'platform.market.update', resourceType: 'market', resourceId: market.country_code, eventType: 'platform.market_changed' });
          return ok(200, market);
        }
        if (method === 'PATCH' && r[1] === 'config') {
          const allowed = ['maintenance_mode', 'default_currency', 'commerce_enabled', 'auto_dispatch_enabled'];
          for (const k of allowed) if (k in body) db.platformConfig[k] = body[k];
          db.platformConfig.version++; db.platformConfig.updated_at = nowIso();
          recordEvent(db, { actorId: user.id, action: 'platform.config.update', resourceType: 'platform_config', resourceId: 'global', eventType: 'platform.config_changed' });
          return ok(200, db.platformConfig);
        }
        if (method === 'POST' && r[1] === 'verification-cases' && r[3] === 'decision') {
          const c = db.verificationCases.get(r[2]);
          if (!c) return err(404, 'NOT_FOUND', 'Verification case not found.');
          if (!['APPROVED', 'REJECTED', 'CHANGES_REQUESTED'].includes(body.decision)) throw new DomainError('VALIDATION', 'Invalid decision.', 400);
          c.status = body.decision; c.reason = body.reason ?? null; c.reviewer_id = user.id; c.decided_at = nowIso();
          recordEvent(db, { actorId: user.id, action: 'platform.verification.decision', resourceType: 'verification_case', resourceId: c.id, eventType: 'provider.verification_decided' });
          return ok(200, c);
        }
      }
      return err(404, 'NOT_FOUND', 'Unknown route.');
    } catch (e) {
      if (e instanceof DomainError) return err(e.status, e.code, e.message, e.details);
      return err(500, 'INTERNAL', 'Unexpected error.');
    }
  }
  return { handle, db };
}
