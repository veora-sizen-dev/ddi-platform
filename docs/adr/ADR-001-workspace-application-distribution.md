# ADR-001: Workspace application distribution

- **Status:** PROPOSED (not approved — Section 22 requires approval before relevant implementation)
- **Date:** 2026-12-20
- **Deciders:** Product / Architecture / Security (to be named)

## Context
Three workspaces (services owner, driver, customer) + platform-owner environment must ship without triplicating logic (Sections 3-4, 26.4).

## Recommended default
One multi-role native Android app (Kotlin/Compose, capability-gated modules) + web parity for owner/customer/admin; driver execution Android-first. Single app avoids three Play listings and shared sync/auth code.

## Alternatives considered
Three separate Android apps; web-only; unified web wrapper.

## Consequences
Shared shell/navigation; role modules gated by workspace resolution + entitlements; web/Android contract parity via OpenAPI. Needs Product approval (OQ-P2-01).

## Approval
- [ ] Approved by: ____  Date: ____  (record dissent/conditions here; supersede with a new ADR rather than editing history)
