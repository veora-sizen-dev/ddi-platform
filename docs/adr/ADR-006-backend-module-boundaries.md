# ADR-006: Backend module boundaries

- **Status:** PROPOSED (not approved — Section 22 requires approval before relevant implementation)
- **Date:** 2026-12-20
- **Deciders:** Product / Architecture / Security (to be named)

## Context
Modular monolith candidate (17.2-17.3); modules must not write each other's tables.

## Recommended default
NestJS modular monolith, separately deployable API + worker, explicit interfaces + domain events, new subscriptions/devices modules own their tables.

## Alternatives considered
Microservices from day one; unstructured monolith.

## Consequences
Module ownership table in 17.2 is normative; extraction later along event seams.

## Approval
- [ ] Approved by: ____  Date: ____  (record dissent/conditions here; supersede with a new ADR rather than editing history)
