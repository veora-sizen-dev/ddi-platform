// Scripted vertical-slice demo (spec 20.3): npm run demo
import { createApp } from '../apps/api/src/app.mjs';
const app = createApp({ devAuth: true });
const H = (u, x = {}) => ({ 'x-demo-user-id': u, 'x-organization-id': 'org-atlas', ...x });
let n = 0; const idem = () => ({ 'idempotency-key': `demo-${++n}` });
const step = async (label, method, path, headers, body) => {
  const r = await app.handle(method, path, headers, body);
  console.log(`${label}: ${r.status}`, JSON.stringify(r.body.data ?? r.body.error).slice(0, 220));
  if (r.status >= 300) process.exit(1);
  return r.body.data;
};
const cargo = await step('1 Customer cargo request', 'POST', '/api/v1/cargo', H('user-customer'),
  { service_id: 'service-road-freight', category_code: 'FURNITURE', description: 'Dining table',
    items: [{ description: 'Table', quantity: 1, weight_kg: '42.5' }],
    pickup: { address: 'Bab Ezzouar, Algiers' }, destination: { address: 'Hydra, Algiers' } });
const order = await step('2 Customer order', 'POST', '/api/v1/orders', H('user-customer'),
  { cargo_id: cargo.id, service_id: 'service-road-freight' });
const quote = await step('3 Provider quote', 'POST', `/api/v1/orders/${order.id}/quotes`, H('user-org-owner'),
  { currency_code: 'DZD', lines: [{ code: 'BASE', description: 'Base', quantity: 1, unit_amount: '3250.00' }] });
const booked = await step('4 Customer accepts + books', 'POST', `/api/v1/quotes/${quote.id}/accept`, H('user-customer', idem()), {});
const job = booked.delivery_job;
await step('5 Dispatcher evaluates candidates', 'POST', `/api/v1/delivery-jobs/${job.id}/evaluate`, H('user-dispatcher'), {});
const assignment = await step('6 Dispatcher assigns Karim + van', 'POST', `/api/v1/delivery-jobs/${job.id}/assignments`,
  H('user-dispatcher', idem()), { driver_id: 'driver-karim', vehicle_id: 'vehicle-van' });
await step('7 Driver accepts', 'POST', `/api/v1/assignments/${assignment.id}/accept`, H('user-driver'), {});
await step('8 Driver confirms pickup', 'POST', `/api/v1/delivery-jobs/${job.id}/pickup-confirmation`, H('user-driver', idem()), {});
await step('9 Driver submits POD', 'POST', `/api/v1/delivery-jobs/${job.id}/proof-of-delivery`, H('user-driver', idem()),
  { recipient_name: 'Authorized Recipient', verification_method: 'OTP' });
await step('10 Customer sees delivered shipment', 'GET', `/api/v1/shipments/${booked.shipment.id}`, H('user-customer'));
await step('11 Platform Owner overview', 'GET', '/api/v1/platform/overview', H('user-platform-owner'));
console.log('\nVertical slice complete. Audit events:', app.db.auditLogs.length,
  '| Outbox events:', app.db.outboxEvents.map(e => e.event_type).join(', '));
