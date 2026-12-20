# DDI — Delivery Drivers Infrastructure

Global-capable logistics, delivery, marketplace, and commerce SaaS built from
**both** specification files (co-sources of truth in `docs/product/`):

- **DDI Technical Specification v1.1.0-draft** (DDI-TS-001, Parts I–II) —
  Services Owners / Delivery Drivers / Customers, Platform Administration,
  11 gated phases PH-0…PH-10.
- **DDI Expanded Technical Specification v1.2, Part III** (Sections 39–51) —
  the three-workspace model below, roadmap W0–W6, open decisions in Section 50.

## Three workspaces + Platform Owner

1. **Delivery Drivers** — mobile-first native Android execution: availability,
   assignment offers, pickup/POD evidence, incidents, vehicle inspections,
   earnings, offline-first sync (DR-001…013, Sec. 41).
2. **Product Owners** — merchants, restaurants, retailers, service providers,
   warehouses: storefront, catalog, inventory, pricing, merchant orders,
   fulfillment handoff, staff, finance/settlements (SO-001…015 extended by
   Sec. 42). Logistics-only providers may disable commerce modules.
3. **Customer Buyers** — consumers and business buyers: discovery, cart or
   cargo/quote request, checkout, tracking, addresses, support, reviews,
   refunds, privacy center (CU-001…013 extended by Sec. 43).

…on one **shared platform core** (identity, tenancy, RBAC/ABAC, catalog,
orders, shipments, dispatch, payments/ledger boundary, notifications, events,
audit), plus a **Platform Owner Development Environment** for configuration,
administration, monitoring, customization (feature flags/markets/languages),
and application lifecycle management (PA-001…005).

Cross-workspace contract (Sec. 44): customer discovers → carts/requests →
checks out → product owner accepts/prepares/hands off → shared core creates
shipment + delivery job → driver accepts/picks up/delivers or reports failure
→ POD validated → finance posted → participants notified. Every command is
idempotent; each workspace sees only its authorized projection.

Language policy (Sec. 39.3/50.7): interface languages are market-config
driven, and Hebrew is excluded from every language selector and
language-management surface. RTL remains available for approved RTL
languages (Arabic in the DZ seed).

## Quick start (zero dependencies, Node ≥ 20)

```bash
npm test     # 11 domain/API tests (vertical slice, commerce, tenant isolation,
             # idempotency, language policy…)
npm run demo # scripted end-to-end slice: cargo → quote → booking → dispatch → POD
npm start    # http://localhost:8080 — switch identity (top right), walk the workspaces
```

Try both journeys in the browser:

- **Logistics:** as **Lina** submit a cargo request → as **Amine** issue a
  quote → as **Lina** accept & book → as **Sara** evaluate dispatch candidates
  (note who is excluded and why), assign → as **Karim** accept, confirm pickup,
  submit POD (or queue offline and sync) → as **Lina** see DELIVERED.
- **Commerce:** as **Lina** browse products, add to cart, checkout → as
  **Amine** (Product Owners) accept the merchant order, mark ready, hand off
  to carrier (creates shipment + delivery job) → dispatch and deliver as above.
- As **Platform Owner** inspect overview, feature flags, markets, audit, outbox.

Android: `apps/driver-android/` (Kotlin + Jetpack Compose, multi-role).
Compile in CI via `.github/workflows/android.yml`
(`:app:assembleDevDebug :app:testDevDebugUnitTest :app:lintDevDebug`) once the
repository exists on GitHub — see the blocker note in
`docs/IMPLEMENTATION_STATUS.md`. Local build: `scripts/build-android.sh`
(requires JDK 17 + Android SDK 35).

## Layout

```text
apps/api/            modular-monolith API (state machines, RBAC, outbox, commerce)
apps/web/            Customer Buyers / Product Owners / Drivers / Platform Owner
apps/driver-android/ native Android (Kotlin + Jetpack Compose, multi-role)
database/            PostgreSQL + PostGIS migrations (incl. Part III commerce)
packages/            OpenAPI (112 paths) + event contracts (69 events)
infrastructure/      docker-compose, env template, CI skeleton
docs/                status, decisions needed, ADRs, operations, product specs
tests/               node:test suites
```

## Status — read this before planning a launch

This is a **foundation + working vertical slices**, not a finished global
production platform. Both specs are review drafts with gated phases
(PH-0…PH-10 and W0–W6) and open legal/market/payment decisions. What is real,
what is a boundary/stub, and what is blocked on owner decisions, accounts, and
the GitHub repository is tracked honestly in
[`docs/IMPLEMENTATION_STATUS.md`](docs/IMPLEMENTATION_STATUS.md) and
[`docs/DECISIONS_NEEDED.md`](docs/DECISIONS_NEEDED.md).
