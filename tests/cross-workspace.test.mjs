// Cross-workspace increment: earnings, inspections, incidents, customer
// care (addresses/support/reviews/refunds), settlements, promotions.
// Spec: v1.1 + v1.2 Part III Sec. 41-44.
import test from 'node:test';
import assert from 'node:assert/strict';
import { createApp } from '../apps/api/src/app.mjs';

const H = (user, extra = {}) => ({ 'x-demo-user-id': user, 'x-organization-id': 'org-atlas', ...extra });
const HO = (user, extra = {}) => ({ 'x-demo-user-id': user, 'x-organization-id': 'org-other', ...extra });
let seq = 0; const idem = () => ({ 'idempotency-key': `xw-${++seq}` });

async function deliveredLogistics(app) {
  const cargo = (await app.handle('POST', '/api/v1/cargo', H('user-customer'), {
    service_id: 'service-road-freight', category_code: 'PARCEL',
    items: [{ description: 'Box', quantity: 1, weight_kg: '2' }],
    pickup: { address: 'A' }, destination: { address: 'B' } })).body.data;
  const order = (await app.handle('POST', '/api/v1/orders', H('user-customer'),
    { cargo_id: cargo.id, service_id: 'service-road-freight' })).body.data;
  const quote = (await app.handle('POST', `/api/v1/orders/${order.id}/quotes`, H('user-org-owner'),
    { lines: [{ code: 'B', description: 'B', quantity: 1, unit_amount: '1000.00' }] })).body.data;
  const { shipment, delivery_job } = (await app.handle('POST', `/api/v1/quotes/${quote.id}/accept`,
    H('user-customer', idem()), {})).body.data;
  const assignment = (await app.handle('POST', `/api/v1/delivery-jobs/${delivery_job.id}/assignments`,
    H('user-dispatcher', idem()), { driver_id: 'driver-karim', vehicle_id: 'vehicle-van' })).body.data;
  await app.handle('POST', `/api/v1/assignments/${assignment.id}/accept`, H('user-driver'), {});
  await app.handle('POST', `/api/v1/delivery-jobs/${delivery_job.id}/pickup-confirmation`, H('user-driver', idem()), {});
  return { order, quote, shipment, delivery_job, assignment };
}

async function commerceOrder(app, { coupon } = {}) {
  const cart = (await app.handle('POST', '/api/v1/customer/carts', H('user-customer'), {})).body.data;
  await app.handle('POST', `/api/v1/customer/carts/${cart.id}/items`, H('user-customer'),
    { catalog_item_id: 'item-dates-1kg', quantity: 2 }); // 2 x 850.00
  const checkout = await app.handle('POST', '/api/v1/customer/checkout-sessions',
    H('user-customer', idem()), { cart_id: cart.id, delivery_address: 'Hydra', coupon_code: coupon });
  return checkout;
}
async function fulfill(app, orderId) {
  await app.handle('POST', `/api/v1/merchant/orders/${orderId}/accept`, H('user-org-owner'), {});
  await app.handle('POST', `/api/v1/merchant/orders/${orderId}/ready`, H('user-org-owner'), {});
  return (await app.handle('POST', `/api/v1/merchant/orders/${orderId}/fulfill`, H('user-org-owner'), {})).body.data;
}

test('driver earnings: POD posts 70% of quote, own-only, payout summary', async () => {
  const app = createApp({ devAuth: true });
  const { delivery_job } = await deliveredLogistics(app);
  const pod = await app.handle('POST', `/api/v1/delivery-jobs/${delivery_job.id}/proof-of-delivery`,
    H('user-driver', idem()), { recipient_name: 'R', verification_method: 'OTP' });
  assert.equal(pod.body.data.earning.amount, '700.00'); // 70% of 1000.00
  assert.equal(pod.body.data.earning.gross_amount, '1000.00');
  const mine = await app.handle('GET', '/api/v1/driver/earnings', H('user-driver'));
  assert.equal(mine.body.data.summary.total_earned, '700.00');
  assert.equal(mine.body.data.summary.pending_payout, '700.00');
  assert.equal(mine.body.data.summary.paid_out, '0.00');
  const other = await app.handle('GET', '/api/v1/driver/earnings', H('user-driver-expired'));
  assert.equal(other.body.data.earnings.length, 0); // never another driver's earnings
  assert.equal((await app.handle('GET', '/api/v1/driver/earnings', H('user-customer'))).status, 403);
  assert.ok(app.db.outboxEvents.some(e => e.event_type === 'driver.earning_posted'));
});

test('vehicle inspection: critical defect blocks vehicle, passing re-inspection unblocks', async () => {
  const app = createApp({ devAuth: true });
  const bad = await app.handle('POST', '/api/v1/driver/inspections', H('user-driver'), {
    vehicle_id: 'vehicle-van', checklist: { brakes: 'FAIL', lights: 'OK' },
    defects: [{ code: 'BRAKES', severity: 'CRITICAL', description: 'Brake failure' }] });
  assert.equal(bad.status, 201);
  assert.equal(bad.body.data.inspection.result, 'FAILED');
  assert.equal(bad.body.data.vehicle.status, 'BLOCKED');
  assert.equal(app.db.vehicles.get('vehicle-van').status, 'BLOCKED');
  const latest = await app.handle('GET', '/api/v1/driver/inspections/latest', H('user-driver'));
  assert.equal(latest.body.data.result, 'FAILED');
  const good = await app.handle('POST', '/api/v1/driver/inspections', H('user-driver'), {
    vehicle_id: 'vehicle-van', checklist: { brakes: 'OK' }, defects: [] });
  assert.equal(good.body.data.inspection.result, 'PASSED');
  assert.equal(app.db.vehicles.get('vehicle-van').status, 'AVAILABLE');
  // Other tenant vehicle / unknown vehicle: 404, no leak. Customer: 403.
  assert.equal((await app.handle('POST', '/api/v1/driver/inspections', H('user-driver'),
    { vehicle_id: 'nope', defects: [] })).status, 404);
  assert.equal((await app.handle('POST', '/api/v1/driver/inspections', H('user-customer'),
    { vehicle_id: 'vehicle-van', defects: [] })).status, 403);
});

test('incidents: assigned driver reports, org ops list, others cannot', async () => {
  const app = createApp({ devAuth: true });
  const { assignment } = await deliveredLogistics(app);
  const res = await app.handle('POST', `/api/v1/assignments/${assignment.id}/incidents`, H('user-driver'),
    { type: 'VEHICLE_BREAKDOWN', severity: 'HIGH', description: 'Engine overheating' });
  assert.equal(res.status, 201);
  assert.equal(res.body.data.status, 'OPEN');
  // A different driver cannot report on Karim's assignment (404).
  assert.equal((await app.handle('POST', `/api/v1/assignments/${assignment.id}/incidents`,
    H('user-driver-expired'), { type: 'X', description: 'y' })).status, 404);
  const ops = await app.handle('GET', '/api/v1/incidents', H('user-dispatcher'));
  assert.equal(ops.body.data.length, 1);
  const otherTenant = await app.handle('GET', '/api/v1/incidents', HO('user-other-owner'));
  assert.equal(otherTenant.body.data.length, 0);
  assert.equal((await app.handle('GET', '/api/v1/incidents', H('user-customer'))).status, 403);
});

test('saved addresses CRUD is own-only', async () => {
  const app = createApp({ devAuth: true });
  const a = (await app.handle('POST', '/api/v1/customer/addresses', H('user-customer'),
    { label: 'Home', line: '12 Rue Didouche', city: 'Algiers', is_default: true })).body.data;
  const b = (await app.handle('POST', '/api/v1/customer/addresses', H('user-customer'),
    { label: 'Office', line: '1 Blvd', city: 'Algiers', is_default: true })).body.data;
  const list = (await app.handle('GET', '/api/v1/customer/addresses', H('user-customer'))).body.data;
  assert.equal(list.length, 2);
  assert.equal(list.filter(x => x.is_default).length, 1);
  assert.equal(list.find(x => x.is_default).id, b.id);
  const patched = await app.handle('PATCH', `/api/v1/customer/addresses/${a.id}`, H('user-customer'), { city: 'Oran' });
  assert.equal(patched.body.data.city, 'Oran');
  // Another user cannot see/patch/delete it.
  assert.equal((await app.handle('GET', '/api/v1/customer/addresses', H('user-org-owner'))).body.data.length, 0);
  assert.equal((await app.handle('PATCH', `/api/v1/customer/addresses/${a.id}`, H('user-org-owner'), { city: 'X' })).status, 404);
  assert.equal((await app.handle('DELETE', `/api/v1/customer/addresses/${a.id}`, H('user-org-owner'))).status, 404);
  assert.equal((await app.handle('DELETE', `/api/v1/customer/addresses/${a.id}`, H('user-customer'))).status, 200);
});

test('support cases + reviews gated on delivered order', async () => {
  const app = createApp({ devAuth: true });
  const { body } = await commerceOrder(app);
  const orderId = body.data.order.id;
  // Review before delivery is rejected; rating validated.
  assert.equal((await app.handle('POST', `/api/v1/customer/orders/${orderId}/reviews`,
    H('user-customer'), { rating: 5 })).status, 422);
  assert.equal((await app.handle('POST', `/api/v1/customer/orders/${orderId}/reviews`,
    H('user-customer'), { rating: 9 })).status, 400);
  const support = await app.handle('POST', `/api/v1/customer/orders/${orderId}/support-cases`,
    H('user-customer'), { subject: 'Late?', message: 'Where is my order?' });
  assert.equal(support.status, 201);
  assert.equal(support.body.data.status, 'OPEN');
  assert.equal((await app.handle('GET', '/api/v1/customer/support-cases', H('user-customer'))).body.data.length, 1);
  assert.equal((await app.handle('GET', '/api/v1/customer/support-cases', H('user-org-owner'))).body.data.length, 0);
  assert.equal((await app.handle('POST', `/api/v1/customer/orders/${orderId}/support-cases`,
    H('user-org-owner'), { subject: 'x', message: 'y' })).status, 404);

  // Fulfill -> dispatch -> POD marks commerce order DELIVERED, review allowed once.
  const { delivery_job } = await fulfill(app, orderId);
  const assignment = (await app.handle('POST', `/api/v1/delivery-jobs/${delivery_job.id}/assignments`,
    H('user-dispatcher', idem()), { driver_id: 'driver-karim', vehicle_id: 'vehicle-van' })).body.data;
  await app.handle('POST', `/api/v1/assignments/${assignment.id}/accept`, H('user-driver'), {});
  await app.handle('POST', `/api/v1/delivery-jobs/${delivery_job.id}/pickup-confirmation`, H('user-driver', idem()), {});
  await app.handle('POST', `/api/v1/delivery-jobs/${delivery_job.id}/proof-of-delivery`,
    H('user-driver', idem()), { recipient_name: 'Lina', verification_method: 'OTP' });
  assert.equal(app.db.commerceOrders.get(orderId).status, 'DELIVERED');
  const review = await app.handle('POST', `/api/v1/customer/orders/${orderId}/reviews`,
    H('user-customer'), { rating: 5, comment: 'Great dates' });
  assert.equal(review.status, 201);
  assert.equal((await app.handle('POST', `/api/v1/customer/orders/${orderId}/reviews`,
    H('user-customer'), { rating: 4 })).status, 409);
});

test('refund flow: request -> merchant approve -> REFUNDED + ledger adjustment; reject restores', async () => {
  const app = createApp({ devAuth: true });
  const { body } = await commerceOrder(app);
  const orderId = body.data.order.id;
  await fulfill(app, orderId); // HANDED_TO_CARRIER
  const req = await app.handle('POST', `/api/v1/customer/orders/${orderId}/refund-requests`,
    H('user-customer'), { reason: 'Damaged' });
  assert.equal(req.status, 201);
  assert.equal(req.body.data.order.status, 'DISPUTED');
  // Duplicate open request + other-tenant decision blocked.
  assert.equal((await app.handle('POST', `/api/v1/customer/orders/${orderId}/refund-requests`,
    H('user-customer'), {})).status, 409);
  const queue = await app.handle('GET', '/api/v1/merchant/refund-requests', H('user-org-owner'));
  assert.equal(queue.body.data.length, 1);
  assert.equal((await app.handle('GET', '/api/v1/merchant/refund-requests', HO('user-other-owner'))).body.data.length, 0);
  assert.equal((await app.handle('POST', `/api/v1/merchant/refund-requests/${req.body.data.refund_request.id}/decision`,
    HO('user-other-owner'), { decision: 'APPROVED' })).status, 404);
  const decided = await app.handle('POST', `/api/v1/merchant/refund-requests/${req.body.data.refund_request.id}/decision`,
    H('user-org-owner'), { decision: 'APPROVED' });
  assert.equal(decided.body.data.order.status, 'REFUNDED');
  assert.equal(decided.body.data.ledger_adjustment.amount, '-1700.00');
  assert.equal(decided.body.data.ledger_adjustment.type, 'REFUND');
  assert.ok(app.db.notifications.some(n => n.user_id === 'user-customer' && /Refund approved/.test(n.message)));

  // Reject path restores previous order status.
  const second = await commerceOrder(app);
  const oid2 = second.body.data.order.id;
  await fulfill(app, oid2);
  const req2 = (await app.handle('POST', `/api/v1/customer/orders/${oid2}/refund-requests`,
    H('user-customer'), { reason: 'Changed mind' })).body.data;
  const rejected = await app.handle('POST', `/api/v1/merchant/refund-requests/${req2.refund_request.id}/decision`,
    H('user-org-owner'), { decision: 'REJECTED', reason: 'Delivered in good condition' });
  assert.equal(rejected.body.data.order.status, 'HANDED_TO_CARRIER');
  assert.equal(rejected.body.data.ledger_adjustment, null);
});

test('merchant settlements: gross, 10% platform fee, net (decimal strings)', async () => {
  const app = createApp({ devAuth: true });
  const { body } = await commerceOrder(app);
  await fulfill(app, body.data.order.id);
  const res = await app.handle('GET', '/api/v1/merchant/finance/settlements', H('user-finance'));
  assert.equal(res.status, 200);
  assert.equal(res.body.data.settlements.length, 1);
  assert.equal(res.body.data.settlements[0].gross_amount, '1700.00');
  assert.equal(res.body.data.settlements[0].platform_fee, '170.00');
  assert.equal(res.body.data.settlements[0].net_amount, '1530.00');
  assert.equal(res.body.data.summary.net_amount, '1530.00');
  // Other tenant sees none of Atlas settlements; customer forbidden.
  const other = await app.handle('GET', '/api/v1/merchant/finance/settlements', HO('user-other-owner'));
  assert.equal(other.body.data.settlements.length, 0);
  assert.equal((await app.handle('GET', '/api/v1/merchant/finance/settlements', H('user-customer'))).status, 403);
});

test('promotions: coupon discount at checkout; invalid/expired rejected; merchant creates', async () => {
  const app = createApp({ devAuth: true });
  const discounted = await commerceOrder(app, { coupon: 'welcome10' }); // case-insensitive
  assert.equal(discounted.status, 201);
  assert.equal(discounted.body.data.order.subtotal_amount, '1700.00');
  assert.equal(discounted.body.data.order.discount_amount, '170.00');
  assert.equal(discounted.body.data.order.total_amount, '1530.00');
  assert.equal(discounted.body.data.order.coupon_code, 'WELCOME10');
  assert.equal(app.db.coupons.get('coupon-welcome10').redemptions, 1);

  const invalid = await commerceOrder(app, { coupon: 'NOPE' });
  assert.equal(invalid.status, 422);
  assert.equal(invalid.body.error.code, 'COUPON_INVALID');

  const created = await app.handle('POST', '/api/v1/merchant/coupons', H('user-org-owner'),
    { code: 'RAMADAN20', percent_off: 20, expires_at: '2020-01-01T00:00:00Z' });
  assert.equal(created.status, 201);
  assert.equal((await app.handle('POST', '/api/v1/merchant/coupons', H('user-org-owner'),
    { code: 'ramadan20', percent_off: 5 })).status, 409); // duplicate code
  const expired = await commerceOrder(app, { coupon: 'RAMADAN20' });
  assert.equal(expired.status, 422);
  assert.equal(expired.body.error.code, 'COUPON_EXPIRED');
  // Failed checkouts must not reserve stock.
  assert.equal(app.db.inventory.get('item-dates-1kg').quantity_reserved, 2);
  assert.equal((await app.handle('POST', '/api/v1/merchant/coupons', H('user-customer'),
    { code: 'HACK', percent_off: 90 })).status, 403);
});
