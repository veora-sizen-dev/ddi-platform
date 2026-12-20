# ADR-011: Cargo policy engine

- **Status:** PROPOSED (not approved — Section 22 requires approval before relevant implementation)
- **Date:** 2026-12-20
- **Deciders:** Product / Architecture / Security (to be named)

## Context
Eligibility rules with versions (Section 11, service_cargo_rules).

## Recommended default
Versioned rule data (not code) with effective dates, assessment records storing rule_version + reasons, approval workflow for rule changes, exception path audited.

## Alternatives considered
Hard-coded eligibility in services.

## Consequences
cargo_eligibility_assessments is the audit trail; rule authoring UI is platform-owner scope.

## Approval
- [ ] Approved by: ____  Date: ____  (record dissent/conditions here; supersede with a new ADR rather than editing history)
