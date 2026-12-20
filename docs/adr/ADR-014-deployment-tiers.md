# ADR-014: Deployment tiers

- **Status:** PROPOSED (not approved — Section 22 requires approval before relevant implementation)
- **Date:** 2026-12-20
- **Deciders:** Product / Architecture / Security (to be named)

## Context
Shared SaaS / Dedicated Cloud / Self-Hosted profiles (17.4, 30.10, OQ-P2-05).

## Recommended default
Shared SaaS at launch; same images/config for Dedicated/Self-Hosted later; business logic identical across profiles.

## Alternatives considered
Self-hosted at launch; dedicated per tenant by default.

## Consequences
Data residency pinned by market config; DR targets are planning values until exercised.

## Approval
- [ ] Approved by: ____  Date: ____  (record dissent/conditions here; supersede with a new ADR rather than editing history)
