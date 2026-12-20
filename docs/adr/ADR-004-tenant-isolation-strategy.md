# ADR-004: Tenant isolation strategy

- **Status:** PROPOSED (not approved — Section 22 requires approval before relevant implementation)
- **Date:** 2026-12-20
- **Deciders:** Product / Architecture / Security (to be named)

## Context
Cross-tenant leak is low-likelihood/very-high-impact (RK-05); Sections 3.3, 30.4.

## Recommended default
Shared DB, tenant_id on every tenant-owned table, app-layer RBAC/ABAC primary + PostgreSQL RLS defense-in-depth (non-superuser app role, fail-closed session setting), finite cross-tenant disclosure paths.

## Alternatives considered
Schema-per-tenant; DB-per-tenant for all; app checks only.

## Consequences
Implemented in database/migrations; DB-AC-01 test required. Dedicated data plane only for Enterprise profile.

## Approval
- [ ] Approved by: ____  Date: ____  (record dissent/conditions here; supersede with a new ADR rather than editing history)
