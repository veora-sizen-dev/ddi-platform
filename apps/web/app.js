const $ = s => document.querySelector(s);
const state = { serviceId: 'service-road-freight', availability: 'ONLINE' };
const orgFor = u => u === 'user-other-owner' ? 'org-other' : 'org-atlas';
const user = () => $('#identity').value;
function log(label, data) {
  $('#log').textContent = `${label}\n${JSON.stringify(data, null, 2)}\n\n` + $('#log').textContent;
}
async function api(method, path, body, extra = {}) {
  const res = await fetch(path, { method, headers: {
    'content-type': 'application/json', 'x-demo-user-id': user(),
    'x-organization-id': orgFor(user()), ...extra },
    body: body ? JSON.stringify(body) : undefined });
  const json = await res.json();
  log(`${method} ${path} → ${res.status}`, json);
  if (!res.ok) throw new Error(json.error?.message ?? res.status);
  return json.data;
}
const idem = () => ({ 'idempotency-key': crypto.randomUUID() });
const esc = s => String(s ?? '').replace(/[&<>"]/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[c]));
const card = html => `<div class="card">${html}</div>`;

document.querySelectorAll('#tabs button').forEach(b => b.onclick = () => {
  document.querySelectorAll('#tabs button').forEach(x => x.classList.toggle('active', x === b));
  document.querySelectorAll('.ws').forEach(x => x.classList.toggle('active', x.id === 'ws-' + b.dataset.ws));
});
// Language policy (v1.2 Sec. 39.3): selector offers market languages only;
// Hebrew is excluded from every language surface.
$('#language').onchange = e => {
  const lang = e.target.value;
  document.documentElement.lang = lang;
  document.documentElement.dir = lang === 'ar' ? 'rtl' : 'ltr';
};

const actions = {
  async loadServices() {
    const services = await api('GET', '/api/v1/services');
    $('#services').innerHTML = services.map(s => card(
      `<strong>${esc(s.name)}</strong> <span class="badge">${esc(s.status)}</span><br>
       ${esc(s.coverage?.[0]?.origin)} → ${esc(s.coverage?.[0]?.destination)} · ${esc(s.currency_code)}<br>
       <button onclick="pickService('${s.id}')">Use this service</button>`)).join('') || 'No published services.';
  },
  async createOrder() {
    const cargo = await api('POST', '/api/v1/cargo', {
      service_id: state.serviceId, category_code: $('#cargoCategory').value,
      description: $('#cargoDesc').value,
      items: [{ description: $('#cargoDesc').value, quantity: 1, weight_kg: $('#cargoWeight').value }],
      pickup: { address: $('#cargoPickup').value }, destination: { address: $('#cargoDest').value } });
    const order = await api('POST', '/api/v1/orders', { cargo_id: cargo.id, service_id: state.serviceId });
    alert(`Order submitted: ${order.status}. Switch to Services Owners to issue a quote.`);
    actions.loadOrders();
  },
  async loadOrders() {
    const orders = await api('GET', '/api/v1/orders');
    const html = [];
    for (const o of orders) {
      const detail = await api('GET', `/api/v1/orders/${o.id}`);
      html.push(card(`Order <code>${o.id.slice(0, 8)}</code> <span class="badge">${esc(o.status)}</span>` +
        (detail.quotes ?? []).map(q => `<br>Quote v${q.version}: <strong>${esc(q.total_amount)} ${esc(q.currency_code)}</strong> (${esc(q.status)}, valid until ${esc(q.valid_until.slice(0, 10))})
          ${q.status === 'ISSUED' ? `<button onclick="acceptQuote('${q.id}')">Accept &amp; book</button>` : ''}`).join('')));
    }
    $('#orders').innerHTML = html.join('') || 'No orders yet.';
  },
  async loadShipments() {
    const shipments = await api('GET', '/api/v1/shipments');
    $('#shipments').innerHTML = shipments.map(s => card(
      `Shipment <code>${s.id.slice(0, 8)}</code> <span class="badge">${esc(s.status)}</span><br>
       ${esc(s.origin?.address ?? '')} → ${esc(s.destination?.address ?? '')}`)).join('') || 'No shipments visible to this identity.';
  },
  async loadOwnerOrders() {
    const orders = await api('GET', '/api/v1/orders');
    $('#ownerOrders').innerHTML = orders.map(o => card(
      `Order <code>${o.id.slice(0, 8)}</code> <span class="badge">${esc(o.status)}</span>
       ${['AWAITING_QUOTE', 'QUOTED'].includes(o.status)
         ? `<button onclick="issueQuote('${o.id}')">Issue quote 3,250.00 DZD</button>` : ''}`)).join('') || 'No orders in this organization.';
  },
  async loadDispatch() {
    const jobs = await api('GET', '/api/v1/delivery-jobs/unassigned');
    $('#dispatch').innerHTML = jobs.map(j => card(
      `Job <code>${j.id.slice(0, 8)}</code> · cargo ${esc(j.cargo_weight_kg)} kg
       <button onclick="evaluateJob('${j.id}')">Evaluate candidates</button>`)).join('') || 'No unassigned jobs. (Book an order first.)';
  },
  async loadDiscovery() {
    const d = await api('GET', '/api/v1/discovery/search');
    $('#discovery').innerHTML = d.items.map(i => card(
      `<strong>${esc(i.name)}</strong> — ${esc(i.price)} ${esc(i.currency_code)} · available ${esc(i.available)}
       <button onclick="addToCart('${i.id}')">Add to cart</button>`)).join('') || 'No published products.';
  },
  async checkout() {
    if (!state.cartId) return alert('Add a product to the cart first.');
    const coupon = $('#couponCode').value.trim();
    const r = await api('POST', '/api/v1/customer/checkout-sessions',
      { cart_id: state.cartId, delivery_address: 'Hydra, Algiers', coupon_code: coupon || undefined }, idem());
    $('#cart').innerHTML = card(`Order <code>${r.order.id}</code> <span class="badge">${esc(r.order.status)}</span>
      subtotal ${esc(r.order.subtotal_amount)} · discount ${esc(r.order.discount_amount)}${r.order.coupon_code ? ' (' + esc(r.order.coupon_code) + ')' : ''}
      · total <strong>${esc(r.order.total_amount)} ${esc(r.order.currency_code)}</strong> · payment ${esc(r.payment_intent.status)}`);
    $('#careOrderId').value = r.order.id;
    state.cartId = null;
  },
  async loadInventory() {
    const rows = await api('GET', '/api/v1/merchant/inventory');
    $('#inventory').innerHTML = rows.map(i => card(
      `${esc(i.item_name)} — on hand ${i.quantity_on_hand}, reserved ${i.quantity_reserved}, available ${i.available}${i.low_stock ? ' · <strong>LOW STOCK</strong>' : ''}`)).join('');
  },
  async loadMerchantOrders() {
    const orders = await api('GET', '/api/v1/merchant/orders');
    $('#merchantOrders').innerHTML = orders.map(o => card(
      `Order <code>${o.id.slice(0,8)}</code> <span class="badge">${esc(o.status)}</span> ${esc(o.total_amount)} ${esc(o.currency_code)}<br>
       ${o.status === 'ORDER_PENDING' ? `<button onclick="merchantOrder('${o.id}','accept')">Accept</button>` : ''}
       ${o.status === 'ACCEPTED' ? `<button onclick="merchantOrder('${o.id}','ready')">Mark ready</button>` : ''}
       ${o.status === 'READY_FOR_HANDOFF' ? `<button onclick="merchantOrder('${o.id}','fulfill')">Hand off to carrier</button>` : ''}`)).join('') || 'No merchant orders.';
  },
  async loadAddresses() {
    const rows = await api('GET', '/api/v1/customer/addresses');
    $('#addresses').innerHTML = rows.map(a => card(
      `<strong>${esc(a.label)}</strong>${a.is_default ? ' <span class="badge">DEFAULT</span>' : ''}<br>${esc(a.line)}, ${esc(a.city)}
       <button onclick="deleteAddress('${a.id}')">Delete</button>`)).join('') || 'No saved addresses.';
  },
  async addAddress() {
    await api('POST', '/api/v1/customer/addresses', { label: $('#addrLabel').value,
      line: $('#addrLine').value, city: $('#addrCity').value, is_default: true });
    actions.loadAddresses();
  },
  async openSupportCase() {
    const c = await api('POST', `/api/v1/customer/orders/${$('#careOrderId').value.trim()}/support-cases`,
      { subject: $('#careSubject').value, message: $('#careSubject').value });
    $('#customerCare').innerHTML = card(`Support case <span class="badge">${esc(c.status)}</span> ${esc(c.subject)}`);
  },
  async loadSupportCases() {
    const rows = await api('GET', '/api/v1/customer/support-cases');
    $('#customerCare').innerHTML = rows.map(c => card(
      `<span class="badge">${esc(c.status)}</span> ${esc(c.subject)}<br><small>${esc(c.created_at)}</small>`)).join('') || 'No support cases.';
  },
  async submitReview() {
    const r = await api('POST', `/api/v1/customer/orders/${$('#careOrderId').value.trim()}/reviews`,
      { rating: Number($('#careRating').value), comment: $('#careSubject').value });
    $('#customerCare').innerHTML = card(`Review published: <strong>${r.rating}/5</strong> ${esc(r.comment)}`);
  },
  async requestRefund() {
    const r = await api('POST', `/api/v1/customer/orders/${$('#careOrderId').value.trim()}/refund-requests`,
      { reason: $('#careSubject').value });
    $('#customerCare').innerHTML = card(`Refund <span class="badge">${esc(r.refund_request.status)}</span>
      ${esc(r.refund_request.amount)} ${esc(r.refund_request.currency_code)} · order ${esc(r.order.status)}`);
  },
  async loadSettlements() {
    const s = await api('GET', '/api/v1/merchant/finance/settlements');
    $('#settlements').innerHTML = s.settlements.map(x => card(
      `Order <code>${x.order_id.slice(0,8)}</code> ${esc(x.status)} · gross ${esc(x.gross_amount)}
       · fee ${esc(x.platform_fee)} (${x.platform_fee_percent}%) · <strong>net ${esc(x.net_amount)} ${esc(x.currency_code)}</strong>`)).join('')
      + card(`<strong>Total net ${esc(s.summary.net_amount)} ${esc(s.summary.currency_code)}</strong> · gross ${esc(s.summary.gross_amount)} · fees ${esc(s.summary.platform_fees)}`);
  },
  async loadRefundQueue() {
    const rows = await api('GET', '/api/v1/merchant/refund-requests');
    $('#refundQueue').innerHTML = rows.map(x => card(
      `Refund <code>${x.id.slice(0,8)}</code> <span class="badge">${esc(x.status)}</span>
       ${esc(x.amount)} ${esc(x.currency_code)} · ${esc(x.reason)}<br>
       ${x.status === 'REQUESTED' ? `<button onclick="refundDecision('${x.id}','APPROVED')">Approve</button>
         <button class="secondary" onclick="refundDecision('${x.id}','REJECTED')">Reject</button>` : ''}`)).join('') || 'No refund requests.';
  },
  async createCoupon() {
    const c = await api('POST', '/api/v1/merchant/coupons',
      { code: $('#couponNewCode').value, percent_off: Number($('#couponPercent').value) });
    $('#coupons').innerHTML = card(`Coupon <strong>${esc(c.code)}</strong> −${c.percent_off}% <span class="badge">${esc(c.status)}</span>`);
  },
  async loadCoupons() {
    const rows = await api('GET', '/api/v1/merchant/coupons');
    $('#coupons').innerHTML = rows.map(c => card(
      `<strong>${esc(c.code)}</strong> −${c.percent_off}% <span class="badge">${esc(c.status)}</span> · redeemed ${c.redemptions}`)).join('') || 'No coupons.';
  },
  async loadEarnings() {
    const e = await api('GET', '/api/v1/driver/earnings');
    $('#earnings').innerHTML = e.earnings.map(x => card(
      `Job <code>${x.delivery_job_id.slice(0,8)}</code> · gross ${esc(x.gross_amount)} × ${x.rate_percent}%
       = <strong>${esc(x.amount)} ${esc(x.currency_code)}</strong> <span class="badge">${esc(x.payout_status)}</span>`)).join('')
      + card(`Total earned <strong>${esc(e.summary.total_earned)}</strong> · pending payout ${esc(e.summary.pending_payout)} · paid ${esc(e.summary.paid_out)} ${esc(e.summary.currency_code)}`);
  },
  async submitInspection() {
    const critical = $('#inspCritical').checked;
    const r = await api('POST', '/api/v1/driver/inspections', { vehicle_id: $('#inspVehicle').value,
      checklist: { brakes: critical ? 'FAIL' : 'OK', lights: 'OK', tires: 'OK' },
      defects: critical ? [{ code: 'BRAKES', severity: 'CRITICAL', description: 'Brake failure reported by driver' }] : [] });
    $('#inspection').innerHTML = card(`Inspection <span class="badge">${esc(r.inspection.result)}</span>
      · vehicle ${esc(r.vehicle.registration)} is <strong>${esc(r.vehicle.status)}</strong>`);
  },
  async loadLatestInspection() {
    const i = await api('GET', '/api/v1/driver/inspections/latest');
    $('#inspection').innerHTML = i ? card(`Latest: <span class="badge">${esc(i.result)}</span> vehicle <code>${esc(i.vehicle_id)}</code><br><small>${esc(i.created_at)}</small>`) : 'No inspections yet.';
  },
  async loadEntitlements() {
    const e = await api('GET', '/api/v1/entitlements/me');
    $('#entitlements').innerHTML = card(`Plan <strong>${esc(e.plan)}</strong> (${esc(e.subscription_status)})<br>${esc(JSON.stringify(e.entitlements))}`);
  },
  async loadAssignments() {
    const list = await api('GET', '/api/v1/drivers/me/assignments');
    $('#assignments').innerHTML = list.map(a => card(
      `Assignment <code>${a.id.slice(0, 8)}</code> <span class="badge">${esc(a.status)}</span><br>
       Job ${esc(a.job?.status)} · Shipment ${esc(a.shipment?.status)}<br>
       ${a.status === 'RESERVED' ? `<button onclick="assignmentAction('${a.id}','accept')">Accept offer</button>
         <button class="secondary" onclick="assignmentAction('${a.id}','reject')">Reject</button>` : ''}
       ${a.job?.status === 'ACCEPTED' ? `<button onclick="pickup('${a.job.id}')">Confirm pickup</button>` : ''}
       ${a.job?.status === 'IN_PROGRESS' ? `<button onclick="pod('${a.job.id}')">Submit POD (delivered)</button>
         <button class="secondary" onclick="queuePodOffline('${a.job.id}')">Queue POD offline</button>
         <button class="secondary" onclick="failDelivery('${a.job.id}')">Report failed delivery</button>` : ''}`
    )).join('') || 'No assignments for this driver.';
    renderOfflineQueue();
  },
  async toggleAvailability() {
    state.availability = state.availability === 'ONLINE' ? 'OFFLINE' : 'ONLINE';
    await api('PATCH', '/api/v1/drivers/me/availability', { availability: state.availability });
    alert('Availability: ' + state.availability);
  },
  async syncOffline() {
    const queue = JSON.parse(localStorage.getItem('ddi-offline-queue') ?? '[]');
    if (!queue.length) return alert('Offline queue is empty.');
    const result = await api('POST', '/api/v1/sync/operations', { operations: queue });
    const done = new Set(result.results.filter(r => r.status === 'ACCEPTED').map(r => r.client_operation_id));
    localStorage.setItem('ddi-offline-queue', JSON.stringify(queue.filter(q => !done.has(q.client_operation_id))));
    renderOfflineQueue(); actions.loadAssignments();
  },
  async loadNotifications() {
    const list = await api('GET', '/api/v1/notifications');
    $('#notifications').innerHTML = list.map(n => card(`${esc(n.message)}<br><small>${esc(n.created_at)}</small>`)).join('') || 'No notifications.';
  },
  async loadOverview() {
    const o = await api('GET', '/api/v1/platform/overview');
    $('#overview').innerHTML = card(Object.entries(o.counts).map(([k, v]) => `${k}: <strong>${v}</strong>`).join(' · ') +
      `<br>Outbox unpublished: <strong>${o.outbox.unpublished}</strong> · Audit events: <strong>${o.audit_events}</strong>` +
      `<br>Verification queue: <strong>${o.verification_queue.length}</strong>`);
    $('#flags').innerHTML = o.feature_flags.map(f => card(
      `<strong>${esc(f.key)}</strong> <span class="badge">${f.enabled ? 'ON' : 'OFF'}</span><br>${esc(f.description)}
       <button onclick="toggleFlag('${f.key}', ${!f.enabled})">${f.enabled ? 'Disable' : 'Enable'}</button>`)).join('');
    $('#markets').innerHTML = o.markets.map(m => card(
      `<strong>${esc(m.country_code)}</strong> <span class="badge">${m.enabled ? 'ENABLED' : 'DISABLED'}</span>
       ${esc(m.currency_code)} · ${esc(m.locales.join(', '))}
       <button onclick="toggleMarket('${m.country_code}', ${!m.enabled})">${m.enabled ? 'Disable' : 'Enable'}</button>`)).join('');
    $('#lifecycle').innerHTML = card(`Phase: ${esc(o.lifecycle.phase)}<br>Spec: ${esc(o.lifecycle.spec)}<br>
      Environments: ${esc(o.lifecycle.environments.join(', '))}<br>
      Maintenance mode: <strong>${o.lifecycle.maintenance_mode}</strong> · Config v${o.config.version}`);
  },
  async toggleMaintenance() {
    const o = await api('GET', '/api/v1/platform/overview');
    await api('PATCH', '/api/v1/platform/config', { maintenance_mode: !o.config.maintenance_mode });
    actions.loadOverview();
  },
  async loadAudit() {
    const [audit, outbox] = [await api('GET', '/api/v1/platform/audit'), await api('GET', '/api/v1/platform/outbox')];
    $('#audit').innerHTML = card(`Audit (latest):<br>` + audit.slice(-8).map(a =>
      `${esc(a.action)} · ${esc(a.resource_type)} · ${esc(a.occurred_at.slice(11, 19))}`).join('<br>') +
      `<br><br>Outbox events: ${outbox.length} (latest: ${esc(outbox.at(-1)?.event_type ?? 'none')})`);
  },
};
document.querySelectorAll('[data-act]').forEach(b => b.onclick = () =>
  actions[b.dataset.act]().catch(e => alert(e.message)));

window.addToCart = async itemId => {
  if (!state.cartId) state.cartId = (await api('POST', '/api/v1/customer/carts', {})).id;
  const cart = await api('POST', `/api/v1/customer/carts/${state.cartId}/items`, { catalog_item_id: itemId, quantity: 1 });
  $('#cart').innerHTML = card('Cart: ' + cart.items.map(i => `${esc(i.name)} ×${i.quantity}`).join(', '));
};
window.deleteAddress = async id => { await api('DELETE', `/api/v1/customer/addresses/${id}`); actions.loadAddresses(); };
window.refundDecision = async (id, decision) => { await api('POST', `/api/v1/merchant/refund-requests/${id}/decision`, { decision }); actions.loadRefundQueue(); actions.loadMerchantOrders(); };
window.merchantOrder = async (id, verb) => { await api('POST', `/api/v1/merchant/orders/${id}/${verb}`, {}); actions.loadMerchantOrders(); actions.loadInventory(); };
window.pickService = id => { state.serviceId = id; alert('Service selected.'); };
window.acceptQuote = async id => { await api('POST', `/api/v1/quotes/${id}/accept`, {}, idem());
  alert('Booked. Shipment + delivery job created — switch to Services Owners → Dispatch.'); actions.loadOrders(); actions.loadShipments(); };
window.issueQuote = async orderId => { await api('POST', `/api/v1/orders/${orderId}/quotes`, {
  currency_code: 'DZD', lines: [
    { code: 'BASE_FARE', description: 'Base transport fee', quantity: 1, unit_amount: '1800.00' },
    { code: 'DISTANCE', description: 'Distance charge', quantity: 1, unit_amount: '950.00' },
    { code: 'HANDLING', description: 'Loading assistance', quantity: 1, unit_amount: '500.00' }],
  assumptions: ['Cargo dimensions as declared.'], exclusions: ['Waiting time not included.'] });
  alert('Quote issued. Switch back to Customer to accept.'); actions.loadOwnerOrders(); };
window.evaluateJob = async jobId => {
  const r = await api('POST', `/api/v1/delivery-jobs/${jobId}/evaluate`, {});
  $('#candidates').innerHTML = r.candidates.map(c => card(
    `${esc(c.driver_name)} + ${esc(c.registration)} — ${c.eligible
      ? `<strong>ELIGIBLE</strong> <button onclick="assignJob('${jobId}','${c.driver_id}','${c.vehicle_id}')">Assign (offer)</button>`
      : `excluded: ${esc(c.exclusions.join(', '))}`}`)).join('');
};
window.assignJob = async (jobId, driverId, vehicleId) => {
  await api('POST', `/api/v1/delivery-jobs/${jobId}/assignments`,
    { driver_id: driverId, vehicle_id: vehicleId, decision_reason: 'Eligible pair selected by dispatcher' }, idem());
  alert('Offer sent. Switch to Delivery Drivers as Karim to accept.'); actions.loadDispatch(); };
window.assignmentAction = async (id, verb) => { await api('POST', `/api/v1/assignments/${id}/${verb}`, {}); actions.loadAssignments(); };
window.pickup = async jobId => { await api('POST', `/api/v1/delivery-jobs/${jobId}/pickup-confirmation`,
  { client_recorded_at: new Date().toISOString() }, idem()); actions.loadAssignments(); };
window.pod = async jobId => { await api('POST', `/api/v1/delivery-jobs/${jobId}/proof-of-delivery`,
  { recipient_name: 'Authorized Recipient', verification_method: 'OTP', condition_code: 'RECEIVED_IN_GOOD_CONDITION' }, idem());
  alert('Delivered. Customer can now see DELIVERED + POD.'); actions.loadAssignments(); };
window.failDelivery = async jobId => { await api('POST', `/api/v1/delivery-jobs/${jobId}/delivery-failure`,
  { reason_code: 'RECIPIENT_UNAVAILABLE' }); actions.loadAssignments(); };
window.queuePodOffline = jobId => {
  const queue = JSON.parse(localStorage.getItem('ddi-offline-queue') ?? '[]');
  queue.push({ client_operation_id: crypto.randomUUID(), type: 'PROOF_OF_DELIVERY', delivery_job_id: jobId,
    payload: { recipient_name: 'Authorized Recipient', verification_method: 'SIGNATURE' } });
  localStorage.setItem('ddi-offline-queue', JSON.stringify(queue));
  renderOfflineQueue();
};
function renderOfflineQueue() {
  const queue = JSON.parse(localStorage.getItem('ddi-offline-queue') ?? '[]');
  $('#offlineQueue').innerHTML = queue.length
    ? queue.map(q => card(`${esc(q.type)} · <span class="badge">PENDING_SYNC</span><br><small>${esc(q.client_operation_id)}</small>`)).join('')
    : 'Queue empty — everything synced.';
}
window.toggleFlag = async (key, enabled) => { await api('PATCH', `/api/v1/platform/feature-flags/${key}`, { enabled }); actions.loadOverview(); };
window.toggleMarket = async (code, enabled) => { await api('PATCH', `/api/v1/platform/markets/${code}`, { enabled }); actions.loadOverview(); };

actions.loadServices().catch(() => {});
renderOfflineQueue();
