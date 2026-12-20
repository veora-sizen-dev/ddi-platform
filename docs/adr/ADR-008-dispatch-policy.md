# ADR-008: Dispatch policy

- **Status:** PROPOSED (not approved — Section 22 requires approval before relevant implementation)
- **Date:** 2026-12-20
- **Deciders:** Product / Architecture / Security (to be named)

## Context
Manual/assisted/automatic modes; assignment concurrency invariant (DBR-003).

## Recommended default
Manual + assisted at launch; automatic behind `dispatch.auto` kill-switch flag with eligibility evaluation and decision_reason audit.

## Alternatives considered
Fully automatic at launch.

## Consequences
One-active-assignment partial unique index holds in all modes; offer expiry job required.

## Approval
- [ ] Approved by: ____  Date: ____  (record dissent/conditions here; supersede with a new ADR rather than editing history)
