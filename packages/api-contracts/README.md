# API Contracts

`openapi.yaml` — OpenAPI 3.1, base path `/api/v1` (§9.1). Covers every §9.6
endpoint, §30.6 Part II additions (devices, subscriptions, client config,
consents, privacy, notification preferences, Play RTDN, health), and
platform-owner admin/config/monitoring/lifecycle under `/platform/*`
(PA-001..005; proposed shape, platform-role + step-up + audit required),
and **v1.2 Part III** (Sections 39-46): `/config/languages` (Hebrew excluded,
Sec. 39.3), `/discovery/search`, `/merchant/*` (storefront, catalog,
inventory, orders accept/reject/ready/fulfill, settlements), `/customer/*`
(carts, checkout-sessions, orders, addresses, support-cases, reviews,
refund-requests), `/driver/earnings`, `/driver/inspections`,
`/assignments/{id}/incidents`. **112 paths, 123 operations.**

Conventions (§9.2-9.4, §30.2): bearer OIDC; `X-Workspace-Type` /
`X-Organization-Id` are validated context hints, never identity;
`Idempotency-Key` required on designated commands (marked per operation);
`X-Correlation-Id`, `X-Client-Version` accepted (426 below minimum);
success/collection/error envelopes; money as decimal strings; cursor
pagination; additive-only changes within v1, `Deprecation`/`Sunset` headers
for removals. Cross-tenant resources return 404, not 403 (§9.4).

CI must validate schema, operation IDs, examples, and breaking-change diff
(§9.9/§30.2) — skeleton in `infrastructure/ci/`. Validate locally:
`python3 -c "import yaml; yaml.safe_load(open('openapi.yaml'))"` (parse only;
use a full OpenAPI validator in CI).
