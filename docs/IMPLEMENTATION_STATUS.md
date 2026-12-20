# DDI Implementation Status

Co-sources of truth (both files govern this project):

1. **v1.1.0-draft** (`docs/product/DDI_Technical_Specification_v1_1_0.md`,
   DDI-TS-001, Parts I-II) — Services Owners / Delivery Drivers / Customers,
   Platform Administration, 11 gated phases PH-0…PH-10 (Section 33).
2. **v1.2 Part III** (`docs/product/DDI_Technical_Specification_v1_2_PartIII.md`,
   Sections 39-51) — three-workspace model: **Delivery Drivers, Product
   Owners, Customer Buyers** on one shared core; Product Owners extends
   Services Owners with commerce/fulfillment, existing Platform Administration
   remains valid; roadmap W0-W6 (Section 49); open decisions Section 50.

Both are **Review Drafts** and do not authorize production launch by
themselves (v1.1 Section 25; v1.2 Section 51). This repository is a controlled
implementation increment under proposed defaults — not a finished global
production SaaS.

## What is built and verified in this increment (PH-0 defaults + PH-1/vertical slice)

| Area | Delivered | Evidence |
|---|---|---|
| Shared core API | Modular-monolith API (`apps/api`), state machines (Sec. 5), RBAC/ABAC + tenant isolation (Sec. 3/7), idempotency (9.8), audit + transactional-outbox intent (10.4/14.4), cargo eligibility (11), dispatch hard-constraint evaluation (SO-008), offline sync endpoint (13) | `npm test` — 11 tests |
| Three workspaces (web) | Customer Buyers, Product Owners, Delivery Drivers in one shell (`apps/web`), EN/AR/FR language selector (Hebrew excluded, Sec. 39.3), wired to the live API | `npm start`, walk the tabs |
| Platform Owner Development Environment | Overview/monitoring, feature flags, market/country policy, versioned platform config + maintenance mode, verification queue, audit/outbox views, lifecycle status (PA-001…005 + Sec. 30.9) | Platform tab; platform tests |
| Product Owners commerce (v1.2) | Storefront/catalog publish, inventory with movement records + reservations, merchant order accept/ready/fulfill → shipment + delivery job; customer discovery/cart/idempotent checkout; Hebrew excluded from language surfaces (Sec. 39.3) | Commerce + language tests (11 total) |
| Cross-workspace comms | Notifications, context messages, device registry, domain events/outbox | API + tests |
| Native Android | Kotlin/Jetpack Compose multi-role app source (`apps/driver-android`): driver module DR-001…013 shape, customer + owner companion, Room offline outbox + WorkManager sync, EN/AR strings | Source only — **not compiled** (no Java/Android SDK in the build environment) |
| Database | PostgreSQL + PostGIS migrations, RLS notes, partial-unique assignment guard, idempotency/quote/POD/ledger guards, subscriptions/entitlements/devices/flags/markets (`database/`) | SQL review; not run against a live Postgres here |
| Contracts | OpenAPI 3.1 — **112 paths** incl. Part III merchant/customer/driver endpoints (`packages/api-contracts`); **69 events** + envelope (`packages/event-contracts`) | YAML/JSON parse + ref checks |
| Infra | docker-compose (API/Postgres/PostGIS/Redis/MinIO), `.env.example` (no secrets), CI skeleton (`infrastructure/`) | Not run (no Docker here) |
| Decisions | ADR-001…014 drafted as **PROPOSED** with recommended defaults (`docs/adr/`) | Awaiting owner approval |

## Honest limitations of this increment

- **Persistence is in-memory** behind an adapter boundary (`apps/api/src/store.mjs`).
  The PostgreSQL schema is delivered, but the API is not yet wired to it.
- **Auth is a dev identity header**, refused unless `DDI_DEV_AUTH=1`.
  Production requires an OIDC provider, MFA/step-up, refresh rotation (ADR-005).
- **Payments/subscriptions are adapter boundaries only.** No fund custody
  (spec Sec. 2); Play Billing stays flag-disabled until the PH-7 policy review
  (OQ-P2-02) and a Play Console account exist.
- **Android is not yet CI-compiled.** Local dependency download is blocked by
  network-permission policy; the GitHub Actions workflow exists
  (`.github/workflows/android.yml`) but has not run — see GitHub blocker below.
  It still needs signing, Play Console, FCM, and device testing (PH-5).
- **GitHub repository creation is blocked by App permission.** Creating the
  private `ddi-platform` repo via the connector returned
  `403 Resource not accessible by integration`. The owner must create the
  private `ddi-platform` repository manually and grant the Muse GitHub App
  access to it; only then can the snapshot be pushed and Android CI run.
- No maps/routing provider, SMS/email/push provider, object storage, or
  malware scanning is connected; interfaces and config points exist.
- Single seeded market (DZ) is enabled; "global" is configuration (markets,
  currencies, locales, cargo policy per country), enabled country by country
  per spec 2.1 — not a simultaneous worldwide launch.

## Phase board (spec Section 37.3, updated)

| Phase | Status | Next gate |
|---|---|---|
| PH-0 Decisions & foundations | **PARTIAL** — defaults proposed, repo/CI/contracts scaffolded | Owner approves ADR/OQ defaults, esp. launch market (OQ-001) |
| PH-1 Platform core | **PARTIAL** — identity/tenancy/RBAC/audit/outbox/idempotency in API; OIDC + Postgres wiring pending | ADR-004/005 approval |
| PH-2 Provider/catalog/documents/devices/notifications | PARTIAL — catalog, devices, notifications; document upload/scan pending | Object storage + scanner choice |
| PH-3 Cargo/orders/pricing/booking | PARTIAL — vertical slice working | Pricing rule engine depth |
| PH-4 Shipments/dispatch/fleet | PARTIAL — lifecycle, eligibility, atomic single-assignment in API | Postgres constraints live |
| PH-5 Driver Android + offline | PARTIAL — source scaffold + sync endpoint tested | SDK compile, device lab |
| PH-6 Tracking/exceptions/POD | PARTIAL — tracking ingest window, failed delivery, POD | Maps provider (ADR-012) |
| PH-7 Finance/subscriptions/Play Billing | **BLOCKED (decision)** | OQ-005/006, OQ-P2-02, payment provider |
| PH-8 Customer/Owner Android + web parity | PARTIAL — web workspaces + Android module stubs | PH-6/7 |
| PH-9 Governance/scale/enterprise | PARTIAL — Platform Owner env foundation | Support volume priorities |
| PH-10 Hardening/compliance/launch | PENDING | All above + Play package |

## v1.2 roadmap mapping (Section 49, W0-W6)

| Phase | Status | Evidence / next gate |
|---|---|---|
| W0 Decisions & contracts | PARTIAL | Both specs adopted as co-sources; contracts extended (112 paths, 69 events); Section 50 decisions still need owner approval (`DECISIONS_NEEDED.md`) |
| W1 Shared core | PARTIAL | Identity/tenancy/RBAC/audit/outbox/idempotency/flags/markets in API; OIDC + Postgres wiring pending |
| W2 Product-owner foundation | PARTIAL | Storefront/catalog publish, inventory movements + reservations, merchant order accept/ready/fulfill → shipment + job; branches/staff depth pending |
| W3 Customer buyer foundation | PARTIAL | Discovery, cart, idempotent checkout, orders, addresses/support/review/refund contracts; payment adapter + consent center pending |
| W4 Driver execution | PARTIAL | Assignments/POD/offline sync + earnings/inspection contracts; Android not yet CI-compiled, encrypted storage + capture pending |
| W5 Cross-workspace operations | PARTIAL | Order→fulfillment→shipment→job→POD chain works in slice; reconciliation/dashboards/runbooks pending |
| W6 Extensions & scale | PENDING | Subscriptions/loyalty/AI/multi-region only after core gates (Sec. 49.7) |

Language policy (Sec. 39.3/50.7) is implemented: Hebrew (`he`/`iw`) is
excluded from every language selector/surface regardless of market config,
verified by test; other languages are market-driven with RTL for approved
RTL languages. Commerce (Sec. 42-43) is enabled by default and flag-toggleable
for logistics-only providers.

## Run it

```bash
npm test     # 11 domain/API tests
npm run demo # scripted vertical slice, step by step
npm start    # http://localhost:8080 — four workspaces, switch identity top-right
```
