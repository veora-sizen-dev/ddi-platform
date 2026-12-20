# Module map (spec 17.2 / 27.2 / v1.2 Sec. 46.1)

The foundation build is a modular monolith in one API process
(`apps/api/src/`). Module boundaries below are enforced by code section and
domain-event (outbox) communication; extracting a module into its own
deployable later must not change its contract.

| Module | Owns | Implemented in |
|---|---|---|
| identity / tenancy | users, organizations, memberships, roles, workspace resolution | `app.mjs` identity section, `domain.mjs` permissions |
| marketplace | provider profiles, services, coverage, publish/pause | `app.mjs` marketplace section |
| cargo | cargo profiles, eligibility assessments (rule-versioned) | `domain.mjs` eligibility, `app.mjs` cargo |
| orders / pricing | requests, immutable quote snapshots, bookings | `app.mjs` quotations |
| logistics | shipments, delivery jobs, attempts, POD | `app.mjs` shipments/driver execution |
| dispatch | candidate evaluation, offers, single-active-assignment | `domain.mjs` evaluateCandidate, `app.mjs` dispatch |
| fleet | drivers, vehicles, qualifications, availability | seed + eligibility checks |
| finance / subscriptions | payment-intent boundary, plans, entitlements (no custody) | `app.mjs` finance section |
| communications | notifications, messages, devices | `app.mjs` shared services |
| governance / platform-owner | verification, flags, markets, config, audit, lifecycle | `app.mjs` platform section |
| documents | metadata + verification state (object storage pending) | schema in `database/` |
| catalog / discovery (v1.2) | storefronts, catalog items, publish/pause, discovery projection | `app.mjs` Part III section |
| inventory / fulfillment (v1.2) | stock, reservations, movement records, merchant order handoff → shipment + job | `app.mjs` Part III section |
| commerce (v1.2) | carts, checkout sessions, commerce orders, support cases, reviews, refund requests | `app.mjs` Part III section |
| driver extensions (v1.2) | earnings projection, vehicle inspections, assignment incidents | contracts in `packages/`; API slice pending |

Dependency rule: the graph stays acyclic (identity → tenancy → marketplace →
cargo → orders → logistics → dispatch; catalog → inventory → commerce → logistics); cross-module effects go through
domain events recorded in the outbox.
