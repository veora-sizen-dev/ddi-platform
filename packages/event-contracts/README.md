# Event Contracts

- `asyncapi.yaml` — AsyncAPI 3.0 catalog; channel per event.
- `catalog.json` — machine-readable index (**69 events**: 27 from §10.3, 24 Part II
  additions, 18 v1.2 Part III additions — merchant/storefront/catalog,
  inventory, merchant-order/fulfillment, cart/checkout, driver earning,
  vehicle inspection, support case, refund requested).
- `schemas/event-envelope.v1.json` — §10.2 envelope; `schemas/<event>.v1.json`
  per event (const `event_type`/`event_version`/`producer`, ID-only payload).

Rules (§10.1/10.4/10.5): events are facts, not commands; written to the
transactional outbox in the same transaction as the state change; at-least-once
delivery, consumers idempotent via `processed_events`; ordering per aggregate
only; poison messages to DLQ without blocking other aggregates; additive
changes within a version, breaking = new version; never broadcast addresses,
phone numbers, OTPs, tokens, payment secrets, or document contents.
Transport (BullMQ first vs broker) is ADR-007, still PROPOSED. The envelope
`event_type` pattern was widened additively to allow multi-segment Part III
types (e.g. `catalog.item.published`).
