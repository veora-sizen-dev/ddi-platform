# ADR-007: Event transport

- **Status:** PROPOSED (not approved — Section 22 requires approval before relevant implementation)
- **Date:** 2026-12-20
- **Deciders:** Product / Architecture / Security (to be named)

## Context
Outbox + at-least-once delivery (10.4); job catalog 30.7.

## Recommended default
Transactional outbox in PostgreSQL + BullMQ/Redis relay and jobs initially; move to a broker only on measured lag/throughput criteria defined before scale.

## Alternatives considered
Kafka/broker from day one; direct publish without outbox (rejected).

## Consequences
Consumers idempotent (processed_events); Redis never source of truth; DLQ + lag alerts.

## Approval
- [ ] Approved by: ____  Date: ____  (record dissent/conditions here; supersede with a new ADR rather than editing history)
