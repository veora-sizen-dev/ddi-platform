// Persistence adapter boundary.
// This foundation build ships an in-memory store so the vertical slice runs
// anywhere with zero dependencies. Production persistence is PostgreSQL +
// PostGIS (see database/migrations/); swapping this module for a SQL-backed
// implementation must not change module or API contracts (spec 17.2/29.2).
import { randomUUID } from 'node:crypto';

export const id = () => randomUUID();
export const nowIso = () => new Date().toISOString();

export function createStore() {
  const db = {
    users: new Map(), organizations: new Map(), memberships: [],
    providerProfiles: new Map(), services: new Map(),
    cargo: new Map(), orders: new Map(), quotes: new Map(), bookings: new Map(),
    shipments: new Map(), deliveryJobs: new Map(), assignments: new Map(),
    drivers: new Map(), vehicles: new Map(),
    proofsOfDelivery: new Map(), deliveryAttempts: [], trackingEvents: [],
    paymentIntents: new Map(), invoices: new Map(), settlements: new Map(),
    documents: new Map(), verificationCases: new Map(),
    devices: new Map(), notifications: [], messages: [], disputes: new Map(),
    subscriptions: new Map(), plans: new Map(),
    catalogItems: new Map(), inventory: new Map(), stockMovements: [],
    carts: new Map(), commerceOrders: new Map(), storefronts: new Map(),
    driverEarnings: new Map(), vehicleInspections: [], incidents: new Map(),
    savedAddresses: new Map(), supportCases: new Map(), reviews: new Map(),
    refundRequests: new Map(), coupons: new Map(), ledgerAdjustments: [],
    featureFlags: new Map(), markets: new Map(),
    auditLogs: [], outboxEvents: [], idempotency: new Map(),
    platformConfig: { version: 1, maintenance_mode: false, default_currency: 'DZD',
      commerce_enabled: true, auto_dispatch_enabled: false, updated_at: nowIso() },
  };
  seed(db);
  return db;
}

function seed(db) {
  const u = (key, name, email, extra = {}) => {
    const user = { id: `user-${key}`, name, email, status: 'ACTIVE', ...extra };
    db.users.set(user.id, user); return user;
  };
  u('platform-owner', 'Platform Owner', 'owner@ddi.example', { platform_role: 'PLATFORM_OWNER' });
  u('org-owner', 'Amine (Atlas Logistics Owner)', 'amine@atlas.example');
  u('dispatcher', 'Sara (Dispatcher)', 'sara@atlas.example');
  u('finance', 'Yacine (Finance)', 'yacine@atlas.example');
  u('driver', 'Karim (Driver)', 'karim@atlas.example');
  u('driver-expired', 'Omar (Driver, expired licence)', 'omar@atlas.example');
  u('customer', 'Lina (Customer)', 'lina@example.com');
  u('other-owner', 'Other Tenant Owner', 'owner@other.example');

  const org = { id: 'org-atlas', tenant_id: 'tenant-atlas', display_name: 'Atlas Logistics',
    legal_name: 'Atlas Logistics SARL', type: 'PROVIDER', status: 'VERIFIED', country_code: 'DZ' };
  const other = { id: 'org-other', tenant_id: 'tenant-other', display_name: 'Other Tenant Co',
    legal_name: 'Other Tenant Co', type: 'PROVIDER', status: 'VERIFIED', country_code: 'DZ' };
  db.organizations.set(org.id, org); db.organizations.set(other.id, other);
  const member = (user_id, organization_id, role) =>
    db.memberships.push({ id: id(), user_id, organization_id, role, status: 'ACTIVE' });
  member('user-org-owner', org.id, 'ORG_OWNER');
  member('user-dispatcher', org.id, 'DISPATCHER');
  member('user-finance', org.id, 'FINANCE');
  member('user-driver', org.id, 'DRIVER');
  member('user-driver-expired', org.id, 'DRIVER');
  member('user-other-owner', other.id, 'ORG_OWNER');

  const provider = { id: 'provider-atlas', organization_id: org.id, provider_type: 'ORGANIZATION',
    verification_status: 'VERIFIED' };
  db.providerProfiles.set(provider.id, provider);
  const svc = (sid, name, status) => db.services.set(sid, {
    id: sid, provider_profile_id: provider.id, organization_id: org.id, name, status,
    category: 'ROAD_FREIGHT', cargo_categories: ['FURNITURE', 'PARCEL', 'PALLET', 'APPLIANCE'],
    coverage: [{ country_code: 'DZ', origin: 'Algiers', destination: 'Nationwide' }],
    quote_mode: 'QUOTATION', currency_code: 'DZD', version: 1 });
  svc('service-road-freight', 'Road Freight — Algiers & Nationwide', 'PUBLISHED');
  svc('service-paused', 'Paused Express (not bookable)', 'PAUSED');

  const driver = (did, user_id, name, licenseUntil, docStatus) => db.drivers.set(did, {
    id: did, user_id, organization_id: org.id, name, status: 'ACTIVE', availability: 'ONLINE',
    qualifications: [{ type: 'LICENSE', code: 'C', valid_until: licenseUntil }],
    documents: [{ type: 'LICENSE', mandatory: true, status: docStatus }] });
  driver('driver-karim', 'user-driver', 'Karim', '2028-06-01T00:00:00Z', 'VERIFIED');
  driver('driver-omar', 'user-driver-expired', 'Omar', '2025-01-01T00:00:00Z', 'EXPIRED');

  const vehicle = (vid, registration, payload) => db.vehicles.set(vid, {
    id: vid, organization_id: org.id, registration, type: 'VAN', status: 'AVAILABLE',
    payload_kg: payload, volume_m3: '12', documents: [{ type: 'INSURANCE', mandatory: true, status: 'VERIFIED' }] });
  vehicle('vehicle-van', '16-12345-16', '1200');
  vehicle('vehicle-small', '16-99999-16', '30');

  // A shipment belonging to another tenant: tenant-isolation tests and demos
  // must never be able to read it from Atlas/customer contexts.
  db.shipments.set('shipment-other-tenant', { id: 'shipment-other-tenant', tenant_id: 'tenant-other',
    organization_id: other.id, customer_user_id: 'user-other-owner', status: 'IN_TRANSIT', version: 1, history: [] });

  // v1.2 Part III: Product Owners storefront/catalog/inventory (Sec. 42)
  db.storefronts.set('storefront-atlas', { id: 'storefront-atlas', organization_id: org.id,
    name: 'Atlas Market', status: 'PUBLISHED', currency_code: 'DZD', country_code: 'DZ' });
  const item = (iid, name, price, stock) => {
    db.catalogItems.set(iid, { id: iid, organization_id: org.id, storefront_id: 'storefront-atlas',
      name, kind: 'PRODUCT', status: 'PUBLISHED', price, currency_code: 'DZD', version: 1 });
    db.inventory.set(iid, { catalog_item_id: iid, organization_id: org.id,
      quantity_on_hand: stock, quantity_reserved: 0, low_stock_threshold: 5 });
  };
  item('item-dates-1kg', 'Organic dates 1kg', '850.00', 50);
  item('item-olive-oil', 'Olive oil 1L', '1200.00', 20);
  item('item-draft', 'Unpublished seasonal box', '3000.00', 0);
  db.catalogItems.get('item-draft').status = 'DRAFT';

  // Promotion seed (v1.2 Sec. 42.1): 10% welcome coupon for Atlas Market.
  db.coupons.set('coupon-welcome10', { id: 'coupon-welcome10', organization_id: org.id,
    code: 'WELCOME10', percent_off: 10, status: 'ACTIVE', redemptions: 0,
    max_redemptions: null, expires_at: '2099-01-01T00:00:00Z', created_at: nowIso() });

  db.verificationCases.set('case-1', { id: 'case-1', provider_profile_id: provider.id,
    organization_id: org.id, status: 'PENDING', reason: null });

  for (const [key, enabled, description] of [
    ['commerce', true, 'Product Owners commerce + Customer cart (v1.2 Part III Sec. 42-43); logistics-only providers may disable'],
    ['auto_dispatch', false, 'Automated dispatch; manual/assisted only until ADR-008 approval'],
    ['customer_android', false, 'Customer Android module (PH-8)'],
    ['owner_android', false, 'Owner/Dispatcher Android companion (PH-8)'],
    ['play_billing', false, 'Google Play Billing for SaaS subscriptions (PH-7, OQ-P2-02)'],
  ]) db.featureFlags.set(key, { key, enabled, description, version: 1, updated_at: nowIso() });

  for (const [code, enabled, currency, locales] of [
    ['DZ', true, 'DZD', ['ar-DZ', 'fr-DZ', 'en']],
    ['FR', false, 'EUR', ['fr-FR', 'en']],
    ['MA', false, 'MAD', ['ar-MA', 'fr-MA']],
  ]) db.markets.set(code, { country_code: code, enabled, currency_code: currency, locales,
    cargo_policy_version: 'cargo-rules/2026-12-20.1', version: 1 });

  for (const [pid, name, price, entitlements] of [
    ['plan-starter', 'Starter', '0.00', { seats: 3, shipments_per_month: 50, dispatch: 'manual' }],
    ['plan-growth', 'Growth', '4900.00', { seats: 15, shipments_per_month: 1000, dispatch: 'assisted' }],
    ['plan-enterprise', 'Enterprise', '19900.00', { seats: -1, shipments_per_month: -1, dispatch: 'assisted', dedicated_cloud: true }],
  ]) db.plans.set(pid, { id: pid, name, price_monthly: price, currency_code: 'DZD', entitlements });
}

// Append-only audit + transactional-outbox intent (spec 10.4, 14.4).
export function recordEvent(db, { actorId, tenantId = null, action, resourceType, resourceId, eventType, payload = {} }) {
  const at = nowIso();
  db.auditLogs.push({ id: id(), actor_id: actorId, tenant_id: tenantId, action,
    resource_type: resourceType, resource_id: resourceId, occurred_at: at });
  if (eventType) db.outboxEvents.push({ id: id(), aggregate_type: resourceType,
    aggregate_id: resourceId, event_type: eventType, payload, occurred_at: at, published_at: null });
}
export function notify(db, userId, category, resourceType, resourceId, message) {
  db.notifications.push({ id: id(), user_id: userId, category, resource_type: resourceType,
    resource_id: resourceId, message, read_at: null, created_at: nowIso() });
}
