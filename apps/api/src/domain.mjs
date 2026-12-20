// Domain rules for DDI (spec Sections 5, 7, 11). Pure functions, no I/O.
// State machines are enforced here; the API layer may only move entities
// through these transitions (spec 5.2: domain commands, never raw updates).

export const TRANSITIONS = {
  order: {
    DRAFT: ['SUBMITTED', 'CANCELLED'],
    SUBMITTED: ['AWAITING_QUOTE', 'CANCELLED', 'REJECTED'],
    AWAITING_QUOTE: ['QUOTED', 'CANCELLED', 'EXPIRED'],
    QUOTED: ['AWAITING_CUSTOMER_CONFIRMATION', 'CONFIRMED', 'CANCELLED', 'EXPIRED'],
    AWAITING_CUSTOMER_CONFIRMATION: ['CONFIRMED', 'CANCELLED', 'EXPIRED'],
    CONFIRMED: ['IN_PROGRESS', 'CANCELLED', 'DISPUTED'],
    IN_PROGRESS: ['COMPLETED', 'CANCELLED', 'DISPUTED'],
    COMPLETED: ['DISPUTED'],
    CANCELLED: [], EXPIRED: [], DISPUTED: ['COMPLETED', 'CANCELLED'], REJECTED: [],
  },
  shipment: {
    CREATED: ['VALIDATED', 'CANCELLED'],
    VALIDATED: ['READY_FOR_ASSIGNMENT', 'ON_HOLD', 'CANCELLED'],
    READY_FOR_ASSIGNMENT: ['ASSIGNED', 'ON_HOLD', 'CANCELLED'],
    ASSIGNED: ['PICKUP_EN_ROUTE', 'READY_FOR_ASSIGNMENT', 'ON_HOLD', 'CANCELLED'],
    PICKUP_EN_ROUTE: ['PICKED_UP', 'DELAYED', 'ON_HOLD', 'CANCELLED'],
    PICKED_UP: ['IN_TRANSIT', 'ON_HOLD'],
    IN_TRANSIT: ['DELIVERY_EN_ROUTE', 'DELAYED', 'ON_HOLD'],
    DELIVERY_EN_ROUTE: ['DELIVERED', 'DELIVERY_FAILED', 'PARTIALLY_DELIVERED', 'DELAYED'],
    DELIVERY_FAILED: ['DELIVERY_EN_ROUTE', 'RETURN_REQUESTED', 'ON_HOLD', 'DISPUTED'],
    PARTIALLY_DELIVERED: ['DELIVERED', 'RETURN_REQUESTED', 'DISPUTED'],
    RETURN_REQUESTED: ['RETURN_IN_TRANSIT'],
    RETURN_IN_TRANSIT: ['RETURNED'],
    ON_HOLD: ['VALIDATED', 'READY_FOR_ASSIGNMENT', 'ASSIGNED', 'IN_TRANSIT', 'CANCELLED'],
    DELAYED: ['PICKUP_EN_ROUTE', 'IN_TRANSIT', 'DELIVERY_EN_ROUTE', 'ON_HOLD'],
    DELIVERED: ['DISPUTED'], RETURNED: [], CANCELLED: [], DISPUTED: ['DELIVERED', 'RETURN_REQUESTED'],
  },
  deliveryJob: {
    CREATED: ['OFFERED', 'CANCELLED'],
    OFFERED: ['ACCEPTED', 'REJECTED', 'EXPIRED', 'CANCELLED'],
    ACCEPTED: ['IN_PROGRESS', 'REASSIGNMENT_REQUIRED', 'CANCELLED'],
    IN_PROGRESS: ['COMPLETED', 'FAILED', 'REASSIGNMENT_REQUIRED'],
    REJECTED: ['CREATED'], EXPIRED: ['CREATED'], FAILED: ['CREATED'],
    REASSIGNMENT_REQUIRED: ['CREATED', 'CANCELLED'],
    COMPLETED: [], CANCELLED: [],
  },
  assignment: {
    PROPOSED: ['RESERVED', 'CANCELLED'],
    RESERVED: ['ACCEPTED', 'DECLINED', 'EXPIRED', 'RELEASED'],
    ACCEPTED: ['ACTIVE', 'RELEASED', 'SUPERSEDED'],
    ACTIVE: ['COMPLETED', 'RELEASED', 'SUPERSEDED'],
    DECLINED: [], EXPIRED: [], RELEASED: [], CANCELLED: [], SUPERSEDED: [], COMPLETED: [],
  },
  quote: {
    DRAFT: ['ISSUED'], ISSUED: ['ACCEPTED', 'REJECTED', 'EXPIRED', 'SUPERSEDED'],
    ACCEPTED: [], REJECTED: [], EXPIRED: [], SUPERSEDED: [],
  },
  payment: {
    CREATED: ['REQUIRES_ACTION', 'AUTHORIZED', 'FAILED'],
    REQUIRES_ACTION: ['AUTHORIZED', 'FAILED'],
    AUTHORIZED: ['CAPTURED', 'VOIDED'],
    CAPTURED: ['SETTLED', 'PARTIALLY_REFUNDED', 'REFUNDED'],
    SETTLED: ['PARTIALLY_REFUNDED', 'REFUNDED'],
    PARTIALLY_REFUNDED: ['REFUNDED'],
    FAILED: [], VOIDED: [], REFUNDED: [],
  },
};

// v1.2 Part III commerce lifecycles (Sec. 42.3 / 43.3)
TRANSITIONS.catalogItem = { DRAFT: ['PUBLISHED', 'ARCHIVED'], PUBLISHED: ['PAUSED', 'ARCHIVED'],
  PAUSED: ['PUBLISHED', 'ARCHIVED'], ARCHIVED: [] };
TRANSITIONS.commerceOrder = { ORDER_PENDING: ['ACCEPTED', 'REJECTED', 'CANCELLED', 'REFUNDED'],
  ACCEPTED: ['PREPARING', 'CANCELLED', 'REFUNDED'], PREPARING: ['READY_FOR_HANDOFF', 'CANCELLED', 'REFUNDED'],
  READY_FOR_HANDOFF: ['HANDED_TO_CARRIER', 'REFUNDED'],
  HANDED_TO_CARRIER: ['DELIVERED', 'DISPUTED', 'REFUNDED'],
  DELIVERED: ['RETURN_REQUESTED', 'DISPUTED', 'REFUNDED'],
  RETURN_REQUESTED: ['REFUNDED', 'DELIVERED'], // DELIVERED = refund rejected, order restored
  REJECTED: [], CANCELLED: [], REFUNDED: [],
  DISPUTED: ['REFUNDED', 'DELIVERED', 'HANDED_TO_CARRIER'] };
// Support / refund lifecycles (v1.2 Sec. 42.1 customer care, 43.1, 44.2)
TRANSITIONS.supportCase = { OPEN: ['IN_PROGRESS', 'RESOLVED', 'CLOSED'],
  IN_PROGRESS: ['RESOLVED', 'CLOSED'], RESOLVED: ['CLOSED', 'OPEN'], CLOSED: [] };
TRANSITIONS.refundRequest = { REQUESTED: ['APPROVED', 'REJECTED'], APPROVED: [], REJECTED: [] };
// Money shares: driver earning rate and platform fee (policy constants;
// production values are market/contract configuration, Sec. 42.7/44.2).
export const DRIVER_EARNING_RATE_PERCENT = 70;
export const PLATFORM_FEE_PERCENT = 10;

// Language policy (v1.2 Sec. 39.3 / 50.7): Hebrew is excluded from every
// language selector and language-management surface, regardless of market
// configuration. Other languages are market-config driven; RTL remains
// available for approved RTL languages.
export const EXCLUDED_LANGUAGES = new Set(['he', 'iw']);
export function visibleLanguages(locales) {
  return (locales ?? []).filter(l => !EXCLUDED_LANGUAGES.has(String(l).toLowerCase().split('-')[0]));
}

export class DomainError extends Error {
  constructor(code, message, status = 422, details = {}) {
    super(message); this.code = code; this.status = status; this.details = details;
  }
}

export function transition(kind, entity, to, actorId, reason = '') {
  const from = entity.status;
  const allowed = TRANSITIONS[kind]?.[from] ?? [];
  if (!allowed.includes(to)) {
    throw new DomainError('STATE_CONFLICT',
      `${kind} cannot move from ${from} to ${to}.`, 409,
      { current_state: from, requested_action: to });
  }
  entity.status = to;
  entity.version = (entity.version ?? 1) + 1;
  entity.history = entity.history ?? [];
  entity.history.push({ from, to, actor_id: actorId, reason, at: new Date().toISOString() });
  return entity;
}

// Money: decimal strings only (spec 9.1). Internal math in integer minor units.
export function toMinor(decimalString) {
  if (typeof decimalString !== 'string' || !/^-?\d+(\.\d{1,2})?$/.test(decimalString)) {
    throw new DomainError('INVALID_MONEY', `Amount must be a decimal string, got: ${decimalString}`, 400);
  }
  const neg = decimalString.startsWith('-');
  const [whole, frac = ''] = decimalString.replace('-', '').split('.');
  const minor = BigInt(whole) * 100n + BigInt(frac.padEnd(2, '0'));
  return neg ? -minor : minor;
}
export function fromMinor(minor) {
  const neg = minor < 0n; const abs = neg ? -minor : minor;
  return `${neg ? '-' : ''}${abs / 100n}.${String(abs % 100n).padStart(2, '0')}`;
}
// Percentage of a decimal-string amount, half-up to the minor unit.
export function percentOf(decimalString, percent) {
  const minor = toMinor(decimalString);
  const pct = BigInt(percent);
  const scaled = minor * pct;
  const rounded = scaled >= 0n ? (scaled + 50n) / 100n : (scaled - 50n) / 100n;
  return fromMinor(rounded);
}
export function subtractMoney(a, b) { return fromMinor(toMinor(a) - toMinor(b)); }
export function addMoney(a, b) { return fromMinor(toMinor(a) + toMinor(b)); }
export function sumLines(lines) {
  let total = 0n;
  for (const l of lines) total += toMinor(l.unit_amount) * BigInt(l.quantity ?? 1);
  return fromMinor(total);
}

// Cargo eligibility (spec 11.3): hard rules first, decision + rule version stored.
export const CARGO_RULE_VERSION = 'cargo-rules/2026-12-20.1';
export const PROHIBITED_CATEGORIES = new Set(['HAZARDOUS_UNLICENSED', 'ILLEGAL_GOODS', 'LIVE_ANIMALS_UNLICENSED']);
export function evaluateCargoEligibility(cargo, service) {
  const reasons = [];
  if (PROHIBITED_CATEGORIES.has(cargo.category_code)) reasons.push(`Category ${cargo.category_code} is prohibited in the enabled market policy.`);
  if (service && service.status !== 'PUBLISHED') reasons.push('Service is not published/bookable.');
  if (service && !(service.cargo_categories ?? []).includes(cargo.category_code)) {
    reasons.push(`Service does not accept category ${cargo.category_code}.`);
  }
  const totalWeight = (cargo.items ?? []).reduce((s, i) => s + Number(i.weight_kg ?? 0) * (i.quantity ?? 1), 0);
  if (!(totalWeight > 0)) reasons.push('Cargo must declare a positive total weight.');
  return { eligible: reasons.length === 0, reasons, rule_version: CARGO_RULE_VERSION, total_weight_kg: totalWeight };
}

// Dispatch eligibility (spec SO-008/J-005): hard constraints before ranking.
// Returns exclusion reasons so dispatchers see *why* a candidate is out.
export function evaluateCandidate({ driver, vehicle, cargoWeightKg, now = new Date() }) {
  const exclusions = [];
  if (!driver || driver.status !== 'ACTIVE') exclusions.push('DRIVER_NOT_ACTIVE');
  if (driver?.availability !== 'ONLINE') exclusions.push('DRIVER_OFFLINE');
  const license = (driver?.qualifications ?? []).find(q => q.type === 'LICENSE');
  if (!license) exclusions.push('LICENSE_MISSING');
  else if (new Date(license.valid_until) < now) exclusions.push('LICENSE_EXPIRED');
  if ((driver?.documents ?? []).some(d => d.mandatory && d.status === 'EXPIRED')) exclusions.push('MANDATORY_DOCUMENT_EXPIRED');
  if (!vehicle || vehicle.status !== 'AVAILABLE') exclusions.push('VEHICLE_UNAVAILABLE');
  if (vehicle && Number(vehicle.payload_kg) < cargoWeightKg) exclusions.push('INSUFFICIENT_PAYLOAD');
  if (vehicle?.documents?.some(d => d.mandatory && d.status === 'EXPIRED')) exclusions.push('VEHICLE_DOCUMENT_EXPIRED');
  return { eligible: exclusions.length === 0, exclusions };
}

// Permission matrix seed (spec 7.3), deny-by-default.
export const ROLE_PERMISSIONS = {
  ORG_OWNER: ['*'],
  ORG_ADMIN: ['organization.*', 'service.*', 'catalog.*', 'inventory.*', 'merchant.*', 'shipment.*', 'dispatch.*', 'driver.*', 'vehicle.*', 'finance.read', 'pricing.*', 'incident.read'],
  OPS_MANAGER: ['service.*', 'catalog.*', 'inventory.*', 'merchant.*', 'shipment.*', 'dispatch.*', 'driver.read', 'vehicle.read', 'pricing.*', 'incident.read'],
  DISPATCHER: ['shipment.read', 'dispatch.*', 'driver.read', 'vehicle.read', 'incident.read'],
  FLEET_MANAGER: ['vehicle.*', 'driver.read', 'shipment.read'],
  DRIVER_MANAGER: ['driver.*', 'vehicle.read', 'shipment.read'],
  FINANCE: ['finance.*', 'shipment.read', 'pricing.read', 'merchant.finance.read', 'merchant.refunds.read'],
  DRIVER: ['driver.self', 'assignment.self', 'pod.self'],
  CUSTOMER: ['customer.self'],
  PLATFORM_OWNER: ['platform.*'],
  PLATFORM_OPERATOR: ['platform.read', 'platform.verification', 'platform.disputes'],
  SUPPORT: ['support.case'],
};
export function hasPermission(role, permission) {
  const grants = ROLE_PERMISSIONS[role] ?? [];
  return grants.some(g => g === '*' || g === permission ||
    (g.endsWith('.*') && permission.startsWith(g.slice(0, -1))));
}
