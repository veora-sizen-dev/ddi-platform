# ADR-005: Authentication provider

- **Status:** PROPOSED (not approved — Section 22 requires approval before relevant implementation)
- **Date:** 2026-12-20
- **Deciders:** Product / Architecture / Security (to be named)

## Context
OIDC bearer tokens (9.1), MFA/step-up needs (30.3), Android PKCE.

## Recommended default
Managed OIDC provider with PKCE, short-lived access + rotating refresh with reuse detection, MFA for owner/admin/finance/platform, step-up for sensitive actions. Vendor choice still open (OQ-P2-04).

## Alternatives considered
Self-hosted IdP; custom auth (rejected).

## Consequences
auth_identities/sessions schema is provider-agnostic; recovery/lockout policy per 30.3.

## Approval
- [ ] Approved by: ____  Date: ____  (record dissent/conditions here; supersede with a new ADR rather than editing history)
