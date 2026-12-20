# ADR-010: Location privacy

- **Status:** PROPOSED (not approved — Section 22 requires approval before relevant implementation)
- **Date:** 2026-12-20
- **Deciders:** Product / Architecture / Security (to be named)

## Context
Live tracking vs consent/retention (Section 12, 30.14, OQ-P2-03).

## Recommended default
Foreground-service tracking during active jobs only, visible indicator, consent ledger, customer visibility policy-gated (`tracking.customer_live`), minimal raw retention then aggregate.

## Alternatives considered
Background always-on location.

## Consequences
Tracking events partitioned for purge; push payloads carry IDs only; retention days set by Legal per market.

## Approval
- [ ] Approved by: ____  Date: ____  (record dissent/conditions here; supersede with a new ADR rather than editing history)
