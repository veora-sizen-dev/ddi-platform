# ADR-003: Customer product scope

- **Status:** PROPOSED (not approved — Section 22 requires approval before relevant implementation)
- **Date:** 2026-12-20
- **Deciders:** Product / Architecture / Security (to be named)

## Context
Optional commerce extension (CU-013) risks scope growth (RK-07).

## Recommended default
Logistics-only baseline; commerce behind `commerce.enabled` flag (default off), order_items reference_id reserved.

## Alternatives considered
Commerce in MVP.

## Consequences
No commerce tables beyond references until flag decision; traceability gate before enabling.

## Approval
- [ ] Approved by: ____  Date: ____  (record dissent/conditions here; supersede with a new ADR rather than editing history)
