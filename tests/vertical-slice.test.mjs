import test from 'node:test';
import assert from 'node:assert/strict';
import { createApp } from '../apps/api/src/app.mjs';

const H = (user, extra = {}) => ({ 'x-demo-user-id': user, 'x-organization-id': 'org-atlas', ...extra });
let seq = 0; const idem = () => ({ 'idempotency-key': `test-${++seq}` });

async function bookedJob(app) {
  const cargo = (await app.handle('POST', '/api/v1/cargo', H('user-customer'), {
    service_id: 'service-road-freight', category_code: 'FURNITURE', description: 'Table',
    items: [{ description: 'Table', quantity: 1, weight_kg: '42.5' }],
    pickup: { address: 'Bab Ezzouar' }, destination: { address: 'Hydra' } })).body.data;
  const order = (await app.handle('POST', '/api/v1/orders', H('user-customer'),
    { cargo_id: cargo.id, service_id: 'service-road-freight' })).body.data;
  const quote = (await app.handle('POST', `/api/v1/orders/${order.id}/quotes`, H('user-org-owner'), {
    currency_code: 'DZD', lines: [{ code: 'BASE', description: 'Base', quantity: 1, unit_amount: '3250.00' }] })).body.data;
  const accepted = await app.handle('POST', `/api/v1/quotes/${quote.id}/accept`,
    H('user-customer', idem()), {});
  return { cargo, order, quote, ...accepted.body.data };
}

test('vertical slice J-003..J-006: cargo → quote → booking → dispatch → pickup → POD → delivered', async () => {
  const app = createApp({ devAuth: true });
  const { order, shipment, delivery_job } = await bookedJob(app);
  assert.equal(order.status, 'CONFIRMED');
  assert.equal(shipment.status, 'READY_FOR_ASSIGNMENT');

  const evaluation = (await app.handle('POST', `/api/v1/delivery-jobs/${delivery_job.id}/evaluate`,
    H('user-dispatcher'), {})).body.data;
  const eligible = evaluation.candidates.filter(c => c.eligible);
  assert.equal(eligible.length, 1); // only Karim + the 1200kg van
  assert.ok(evaluation.candidates.some(c => c.exclusions.includes('LICENSE_EXPIRED')));
  assert.ok(evaluation.candidates.some(c => c.exclusions.includes('INSUFFICIENT_PAYLOAD')));

  const assignment = (await app.handle('POST', `/api/v1/delivery-jobs/${delivery_job.id}/assignments`,
    H('user-dispatcher', idem()), { driver_id: 'driver-karim', vehicle_id: 'vehicle-van' })).body.data;
  assert.equal(assignment.status, 'RESERVED');

  // Second active assignment for the same job must conflict (SO-008).
  const dup = await app.handle('POST', `/api/v1/delivery-jobs/${delivery_job.id}/assignments`,
    H('user-dispatcher', idem()), { driver_id: 'driver-karim', vehicle_id: 'vehicle-van' });
  assert.equal(dup.status, 409);

  const accepted = await app.handle('POST', `/api/v1/assignments/${assignment.id}/accept`, H('user-driver'), {});
  assert.equal(accepted.body.data.status, 'ACCEPTED');
  const pickup = await app.handle('POST', `/api/v1/delivery-jobs/${delivery_job.id}/pickup-confirmation`,
    H('user-driver', idem()), {});
  assert.equal(pickup.body.data.shipment.status, 'IN_TRANSIT');
  const pod = await app.handle('POST', `/api/v1/delivery-jobs/${delivery_job.id}/proof-of-delivery`,
    H('user-driver', idem()), { recipient_name: 'Recipient', verification_method: 'OTP' });
  assert.equal(pod.body.data.shipment.status, 'DELIVERED');

  const customerView = await app.handle('GET', `/api/v1/shipments/${shipment.id}`, H('user-customer'));
  assert.equal(customerView.body.data.status, 'DELIVERED');
  assert.ok(app.db.outboxEvents.some(e => e.event_type === 'shipment.delivered'));
  assert.ok(app.db.auditLogs.length >= 6);
});

test('tenant isolation: other tenant shipment is invisible (404, no existence leak)', async () => {
  const app = createApp({ devAuth: true });
  for (const u of ['user-customer', 'user-org-owner', 'user-dispatcher']) {
    const res = await app.handle('GET', '/api/v1/shipments/shipment-other-tenant', H(u));
    assert.equal(res.status, 404, u);
  }
  const list = await app.handle('GET', '/api/v1/shipments', H('user-org-owner'));
  assert.ok(!list.body.data.some(s => s.id === 'shipment-other-tenant'));
});

test('idempotency: replay returns original booking; different body conflicts', async () => {
  const app = createApp({ devAuth: true });
  const cargo = (await app.handle('POST', '/api/v1/cargo', H('user-customer'), {
    service_id: 'service-road-freight', category_code: 'PARCEL',
    items: [{ description: 'Box', quantity: 1, weight_kg: '2' }] })).body.data;
  const order = (await app.handle('POST', '/api/v1/orders', H('user-customer'),
    { cargo_id: cargo.id, service_id: 'service-road-freight' })).body.data;
  const quote = (await app.handle('POST', `/api/v1/orders/${order.id}/quotes`, H('user-org-owner'),
    { lines: [{ code: 'B', description: 'B', quantity: 1, unit_amount: '100.00' }] })).body.data;
  const key = { 'idempotency-key': 'accept-once' };
  const first = await app.handle('POST', `/api/v1/quotes/${quote.id}/accept`, H('user-customer', key), {});
  const replay = await app.handle('POST', `/api/v1/quotes/${quote.id}/accept`, H('user-customer', key), {});
  assert.equal(replay.body.data.booking.id, first.body.data.booking.id);
  assert.equal(app.db.bookings.size, 1);
  const conflict = await app.handle('POST', `/api/v1/quotes/${quote.id}/accept`,
    H('user-customer', key), { different: true });
  assert.equal(conflict.status, 409);
  const missing = await app.handle('POST', `/api/v1/quotes/${quote.id}/accept`, H('user-customer'), {});
  assert.equal(missing.status, 400);
});

test('authorization: dispatcher cannot issue quotes; customer cannot use platform env', async () => {
  const app = createApp({ devAuth: true });
  const { order } = await bookedJob(app);
  const res = await app.handle('POST', `/api/v1/orders/${order.id}/quotes`, H('user-dispatcher'),
    { lines: [{ code: 'B', description: 'B', quantity: 1, unit_amount: '1.00' }] });
  assert.equal(res.status, 403);
  assert.equal((await app.handle('GET', '/api/v1/platform/overview', H('user-customer'))).status, 403);
  assert.equal((await app.handle('GET', '/api/v1/me', {})).status, 401);
});

test('cargo eligibility blocks prohibited categories and paused services', async () => {
  const app = createApp({ devAuth: true });
  const cargo = (await app.handle('POST', '/api/v1/cargo', H('user-customer'), {
    service_id: 'service-road-freight', category_code: 'HAZARDOUS_UNLICENSED',
    items: [{ description: 'x', quantity: 1, weight_kg: '1' }] })).body.data;
  const res = await app.handle('POST', '/api/v1/orders', H('user-customer'),
    { cargo_id: cargo.id, service_id: 'service-road-freight' });
  assert.equal(res.status, 422);
  const services = await app.handle('GET', '/api/v1/services', H('user-customer'));
  assert.ok(!services.body.data.some(s => s.id === 'service-paused'));
});

test('failed delivery is explicit and cannot jump to delivered (J-007)', async () => {
  const app = createApp({ devAuth: true });
  const { delivery_job, shipment } = await bookedJob(app);
  const assignment = (await app.handle('POST', `/api/v1/delivery-jobs/${delivery_job.id}/assignments`,
    H('user-dispatcher', idem()), { driver_id: 'driver-karim', vehicle_id: 'vehicle-van' })).body.data;
  await app.handle('POST', `/api/v1/assignments/${assignment.id}/accept`, H('user-driver'), {});
  await app.handle('POST', `/api/v1/delivery-jobs/${delivery_job.id}/pickup-confirmation`, H('user-driver', idem()), {});
  const failed = await app.handle('POST', `/api/v1/delivery-jobs/${delivery_job.id}/delivery-failure`,
    H('user-driver'), { reason_code: 'RECIPIENT_UNAVAILABLE' });
  assert.equal(failed.body.data.shipment.status, 'DELIVERY_FAILED');
  assert.equal(failed.body.data.attempt.attempt_no, 1);
  const view = await app.handle('GET', `/api/v1/shipments/${shipment.id}`, H('user-customer'));
  assert.equal(view.body.data.status, 'DELIVERY_FAILED');
});

test('offline sync replay is idempotent and per-operation (J-008)', async () => {
  const app = createApp({ devAuth: true });
  const { delivery_job } = await bookedJob(app);
  const assignment = (await app.handle('POST', `/api/v1/delivery-jobs/${delivery_job.id}/assignments`,
    H('user-dispatcher', idem()), { driver_id: 'driver-karim', vehicle_id: 'vehicle-van' })).body.data;
  await app.handle('POST', `/api/v1/assignments/${assignment.id}/accept`, H('user-driver'), {});
  const ops = { operations: [
    { client_operation_id: 'op-pickup-1', type: 'PICKUP_CONFIRMATION', delivery_job_id: delivery_job.id, payload: {} },
    { client_operation_id: 'op-pod-1', type: 'PROOF_OF_DELIVERY', delivery_job_id: delivery_job.id,
      payload: { recipient_name: 'Recipient', verification_method: 'SIGNATURE' } },
    { client_operation_id: 'op-bad', type: 'NOPE', delivery_job_id: delivery_job.id, payload: {} },
  ] };
  const first = await app.handle('POST', '/api/v1/sync/operations', H('user-driver'), ops);
  assert.deepEqual(first.body.data.results.map(r => r.status), ['ACCEPTED', 'ACCEPTED', 'REJECTED']);
  const replay = await app.handle('POST', '/api/v1/sync/operations', H('user-driver'), ops);
  assert.deepEqual(replay.body.data.results.map(r => r.status), ['ACCEPTED', 'ACCEPTED', 'REJECTED']);
  assert.equal(app.db.proofsOfDelivery.size, 1); // no duplicate POD on replay
});

test('platform owner env: flags, markets, config are versioned + audited; billing gated', async () => {
  const app = createApp({ devAuth: true });
  const overview = await app.handle('GET', '/api/v1/platform/overview', H('user-platform-owner'));
  assert.equal(overview.status, 200);
  assert.ok(overview.body.data.feature_flags.some(f => f.key === 'commerce' && f.enabled)); // v1.2 Part III default
  const flag = await app.handle('PATCH', '/api/v1/platform/feature-flags/commerce',
    H('user-platform-owner'), { enabled: false });
  assert.equal(flag.body.data.version, 2);
  const market = await app.handle('PATCH', '/api/v1/platform/markets/FR', H('user-platform-owner'), { enabled: true });
  assert.equal(market.body.data.enabled, true);
  assert.ok(app.db.auditLogs.some(a => a.action === 'platform.flag.update'));
  const billing = await app.handle('POST', '/api/v1/subscriptions/play-purchases/verify',
    H('user-org-owner'), { purchase_token: 'x' });
  assert.equal(billing.status, 422); // disabled until PH-7 policy review
});

test('expired offer cannot be accepted (DR-004)', async () => {
  const app = createApp({ devAuth: true });
  const { delivery_job } = await bookedJob(app);
  const assignment = (await app.handle('POST', `/api/v1/delivery-jobs/${delivery_job.id}/assignments`,
    H('user-dispatcher', idem()), { driver_id: 'driver-karim', vehicle_id: 'vehicle-van',
      offer_expires_at: '2020-01-01T00:00:00Z' })).body.data;
  const res = await app.handle('POST', `/api/v1/assignments/${assignment.id}/accept`, H('user-driver'), {});
  assert.equal(res.status, 422);
  assert.equal(res.body.error.code, 'OFFER_EXPIRED');
});

test('v1.2 commerce: discovery → cart → checkout reserves stock → merchant fulfill creates shipment+job', async () => {
  const app = createApp({ devAuth: true });
  const discovery = await app.handle('GET', '/api/v1/discovery/search', H('user-customer'));
  assert.ok(discovery.body.data.items.some(i => i.id === 'item-dates-1kg'));
  assert.ok(!discovery.body.data.items.some(i => i.id === 'item-draft')); // unpublished hidden
  const cart = (await app.handle('POST', '/api/v1/customer/carts', H('user-customer'), {})).body.data;
  await app.handle('POST', `/api/v1/customer/carts/${cart.id}/items`, H('user-customer'),
    { catalog_item_id: 'item-dates-1kg', quantity: 2 });
  const checkout = await app.handle('POST', '/api/v1/customer/checkout-sessions',
    H('user-customer', idem()), { cart_id: cart.id, delivery_address: 'Hydra, Algiers' });
  assert.equal(checkout.status, 201);
  assert.equal(checkout.body.data.order.total_amount, '1700.00');
  assert.equal(app.db.inventory.get('item-dates-1kg').quantity_reserved, 2);
  const orderId = checkout.body.data.order.id;
  // Customer cannot run merchant commands; other tenant cannot see the order queue item as theirs.
  assert.equal((await app.handle('POST', `/api/v1/merchant/orders/${orderId}/accept`, H('user-customer'), {})).status, 403);
  await app.handle('POST', `/api/v1/merchant/orders/${orderId}/accept`, H('user-org-owner'), {});
  await app.handle('POST', `/api/v1/merchant/orders/${orderId}/ready`, H('user-org-owner'), {});
  const fulfilled = await app.handle('POST', `/api/v1/merchant/orders/${orderId}/fulfill`, H('user-org-owner'), {});
  assert.equal(fulfilled.body.data.order.status, 'HANDED_TO_CARRIER');
  assert.equal(fulfilled.body.data.shipment.status, 'READY_FOR_ASSIGNMENT');
  assert.ok(fulfilled.body.data.delivery_job.id);
  assert.equal(app.db.inventory.get('item-dates-1kg').quantity_on_hand, 48);
  assert.ok(app.db.stockMovements.some(m => m.reason === 'FULFILLMENT_HANDOFF'));
});

test('v1.2 language policy: Hebrew never appears in language list (Sec. 39.3)', async () => {
  const app = createApp({ devAuth: true });
  app.db.markets.get('DZ').locales = ['ar-DZ', 'fr-DZ', 'en', 'he-IL', 'iw'];
  const res = await app.handle('GET', '/api/v1/config/languages?market=DZ', H('user-customer'));
  assert.deepEqual(res.body.data.languages, ['ar-DZ', 'fr-DZ', 'en']);
});
