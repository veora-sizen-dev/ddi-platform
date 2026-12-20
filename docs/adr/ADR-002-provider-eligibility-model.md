# ADR-002: Provider eligibility model

- **Status:** PROPOSED (not approved — Section 22 requires approval before relevant implementation)
- **Date:** 2026-12-20
- **Deciders:** Product / Architecture / Security (to be named)

## Context
Providers may be organizations or independent individuals (8.2 provider_profiles exactly-one-owner).

## Recommended default
Support both from day one: organization provider and independent provider, same verification case flow with type-specific document checklists.

## Alternatives considered
Organizations only at launch; independent only.

## Consequences
Dispatch, subscriptions (per tenant or independent provider, 30.5.1) and payouts must handle both owner contexts.

## Approval
- [ ] Approved by: ____  Date: ____  (record dissent/conditions here; supersede with a new ADR rather than editing history)
