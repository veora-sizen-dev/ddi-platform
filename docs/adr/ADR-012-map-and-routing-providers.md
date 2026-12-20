# ADR-012: Map and routing providers

- **Status:** PROPOSED (not approved — Section 22 requires approval before relevant implementation)
- **Date:** 2026-12-20
- **Deciders:** Product / Architecture / Security (to be named)

## Context
Market coverage/licensing/cost unknown per launch market (17.3).

## Recommended default
Provider-adapter pattern, MapLibre client, OSRM/GraphHopper or managed routing per market after coverage validation; offline/degraded fallback defined.

## Alternatives considered
Single global vendor lock-in.

## Consequences
No routing decision may block dispatch correctness; ETA is derived data, droppable under failure (30.7).

## Approval
- [ ] Approved by: ____  Date: ____  (record dissent/conditions here; supersede with a new ADR rather than editing history)
