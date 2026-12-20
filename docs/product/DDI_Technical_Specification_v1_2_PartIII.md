# Delivery Drivers Infrastructure (DDI)
## Expanded Technical Specification v1.2

**Document ID:** DDI-TS-001  
**Version:** 1.2.0-draft  
**Status:** Review Draft — Not Approved for Implementation  
**Source:** DDI Technical Specification v1.1.0-draft plus the expanded capability catalog  
**Product Scope:** Global logistics, delivery, marketplace, and commerce platform  
**Architecture Style:** API-first, domain-driven design, modular monolith, event-driven integration, cloud-native deployment path  
**Workspace Scope:** Delivery Drivers, Product Owners, and Customer Buyers  

---

## Part III notice

Part I and Part II of v1.1 remain preserved below this expansion. Part III converts the flat capability catalog into an implementable three-workspace architecture. It does not make every future capability a launch requirement. Each capability is classified as shared platform, workspace capability, optional extension, or deferred capability.

The three primary workspaces are:

1. **Delivery Drivers Workspace** — mobile-first execution, availability, navigation, pickup, delivery, evidence, safety, earnings, and offline synchronization.
2. **Product Owners Workspace** — merchants, restaurants, retailers, service providers, warehouse operators, and other sellers that create products or services, manage orders, inventory, fulfillment, branches, staff, payments, and analytics.
3. **Customer Buyers Workspace** — consumers and business buyers that discover products and services, create carts and requests, pay, track orders, receive deliveries, and obtain support.

The existing Services Owners and Platform Administration workspaces remain valid. Product Owners extends the commercial and fulfillment capabilities of Services Owners. The three workspaces share one identity, tenant, order, shipment, payment, notification, and audit model.

---

# 39. Three-workspace platform model

## 39.1 Workspace responsibility boundaries

| Workspace | Owns | Reads through authorized contracts | Must not own |
|---|---|---|---|
| Delivery Drivers | Driver state, vehicle readiness, assignment execution, route progress, pickup/delivery evidence, incidents, device sync state | Job, shipment, stop, customer contact, payout summary, support case | Product catalog authority, customer payment credentials, merchant accounting policy |
| Product Owners | Organization, branches, catalog, inventory, pricing, promotions, orders, fulfillment, staff, merchant finance, customer service | Shipment progress, driver ETA, delivery evidence, payment status, customer requests | Driver private data, raw payment credentials, unauthorized customer profiles |
| Customer Buyers | Customer account, saved locations, cart, requests, orders, payment selection, tracking view, reviews, support cases | Published catalog, quote, order status, shipment milestones, permitted POD, refund status | Internal dispatch controls, other customers’ data, driver private documents |
| Shared Core | Identity, tenancy, authorization, orders, shipments, payments, ledger, events, search, notifications, files, audit, policy | N/A | Workspace-specific presentation and local workflow state |

## 39.2 Shared platform capabilities

The following capabilities are implemented once in the Shared Platform Core and exposed through workspace-specific APIs and UI contracts:

- Enterprise tenancy, organization management, branches, teams, invitations, roles, RBAC, ABAC, and tenant isolation.
- Authentication, session management, OAuth 2.0, OpenID Connect, MFA, passkeys, biometric re-authentication, device registry, and secure recovery.
- API gateway, versioning, API keys, rate limits, idempotency, webhooks, REST APIs, selected GraphQL read models, and WebSocket or SSE updates.
- PostgreSQL and PostGIS persistence, migrations, indexing, full-text search, geospatial queries, caching, object storage, backup, recovery, and retention.
- Orders, order items, shipments, delivery jobs, stops, assignments, pricing snapshots, payments, refunds, ledger entries, invoices, and payout records.
- Documents, OCR, malware scanning, version history, verification cases, consent, privacy requests, and audit trails.
- Notification templates, push notifications, email, SMS, in-app messaging, emergency alerts, communication history, and notification preferences.
- Feature flags, remote configuration, market configuration, country rules, tax configuration, currency, time zones, and localization.
- Observability, logs, traces, metrics, crash reporting, uptime monitoring, security alerts, incident management, and support tooling.
- Search, analytics events, reporting models, data governance, data lifecycle controls, and export authorization.

## 39.3 Workspace isolation and shared identity

A person has one canonical identity and may hold a driver profile, a product-owner membership, and a customer profile at the same time. The active workspace is a presentation and authorization context. It is never a security boundary by itself.

Every protected command MUST validate the authenticated user, active workspace, tenant, role, resource relationship, market policy, and feature entitlement. A client-provided workspace or tenant identifier MUST NOT grant access.

The interface MUST hide Hebrew from all language selectors and language-management screens. Other enabled languages MUST be driven by market configuration. RTL support remains available for configured RTL languages that are approved for the launch market.

---

# 40. Capability allocation across the three workspaces

## 40.1 Capability classification

| Class | Meaning | Examples |
|---|---|---|
| Shared mandatory | Required by all workspaces or by the platform boundary | IAM, tenant isolation, API security, notifications, audit, payments state, localization |
| Driver mandatory | Required for driver execution | assignments, GPS, background location, offline queue, POD, vehicle inspection |
| Product-owner mandatory | Required to sell or fulfill products/services | catalog, branches, inventory, orders, pricing, fulfillment, staff, merchant finance |
| Customer mandatory | Required to discover, buy, and receive | search, cart or request, checkout, tracking, support, reviews |
| Optional extension | Designed and contractually separated from the core | subscriptions, marketplace, AI recommendations, advanced WMS, loyalty |
| Deferred or regulated | Requires market, legal, or operational approval | escrow, stored value, hazardous cargo, customs automation, biometric identity verification |

## 40.2 Shared capability matrix

| Capability family | Driver | Product owner | Customer buyer | Primary implementation |
|---|---|---|---|---|
| Identity and access | Driver profile and device security | Organization membership and staff roles | Personal or business account | `identity`, `organizations`, `authorization` |
| Tenant and workspace | Driver-to-provider relationship | Organization, branch, team, merchant tenant | Personal account or buyer organization | `tenancy`, `workspace-context` |
| Catalog and discovery | Job context only | Create, publish, price, pause | Search, filter, view, save | `catalog`, `search` |
| Cart and ordering | Assignment reference | Accept and fulfill order | Create cart/request and confirm | `orders`, `checkout` |
| Shipment and dispatch | Execute assigned job | Create, plan, assign, monitor | View permitted milestones | `shipments`, `dispatch` |
| Payments and finance | Earnings and payout view | Charges, fees, refunds, settlements | Payment method and receipt | `payments`, `ledger`, `payouts` |
| Communication | Dispatcher and support chat | Customer support and operations chat | Support and order communication | `communications`, `notifications` |
| Analytics | Personal performance and earnings | Sales, inventory, delivery, finance | Order history and personal insights | `analytics`, `reporting` |
| Security and compliance | Documents, safety, location consent | Business verification and audit | Consent, privacy, purchase records | `compliance`, `audit` |

---

# 41. Delivery Drivers Workspace infrastructure

## 41.1 Driver workspace product surface

The Delivery Drivers Workspace is a native Android application with a responsive web fallback for approved operational users. Android is the authoritative execution client for background location, camera capture, barcode scanning, offline work, and device-integrated notifications.

### Driver modules

| Module | Responsibilities | Key screens |
|---|---|---|
| Driver identity | Profile, verification, qualifications, documents, emergency contacts | Home, profile, documents, security |
| Availability | Online state, shifts, breaks, service zones | Availability, schedule, shift detail |
| Job marketplace | Eligible offers, offer expiry, acceptance and rejection | Available jobs, job detail |
| Assignment execution | Pickup, transit, delivery, return, exception handling | Assignment detail, stop list, active trip |
| Navigation and location | GPS, map, route handoff, geofencing, last-known location | Map, route, location status |
| Evidence capture | OTP, signature, photo, barcode, scan, condition notes | Pickup proof, POD, incident capture |
| Vehicle operations | Registration, inspection, defects, maintenance state | Vehicle, pre-trip inspection |
| Earnings | Job earnings, adjustments, payout state | Earnings, payout history |
| Communications | Dispatcher, support, customer contact, emergency escalation | Messages, support, safety center |
| Offline and sync | Durable queue, retries, conflicts, sync status | Sync center, pending actions |

## 41.2 Driver domain model

Core entities are `driver_profile`, `driver_qualification`, `driver_document`, `driver_availability`, `driver_shift`, `vehicle`, `vehicle_inspection`, `delivery_job`, `assignment`, `route`, `route_stop`, `location_sample`, `pickup_evidence`, `delivery_evidence`, `incident`, `driver_earning`, `payout_record`, `device`, and `sync_operation`.

A driver profile is separate from a user identity. Qualification is separate from availability. Availability is separate from assignment. Assignment is separate from shipment. This separation prevents an online driver from being treated as eligible when a license, vehicle, market rule, or assignment constraint fails.

## 41.3 Driver APIs

| Method | Endpoint | Purpose |
|---|---|---|
| GET | `/v1/driver/me` | Retrieve the driver profile and current eligibility summary |
| PATCH | `/v1/driver/me` | Update permitted profile fields |
| GET | `/v1/driver/assignments` | List current and historical assignments |
| POST | `/v1/driver/assignments/{id}/accept` | Accept an offer with idempotency protection |
| POST | `/v1/driver/assignments/{id}/reject` | Reject an offer with a reason |
| POST | `/v1/assignments/{id}/arrive` | Record arrival at an authorized stop |
| POST | `/v1/assignments/{id}/pickup` | Submit pickup confirmation and evidence references |
| POST | `/v1/assignments/{id}/delivery` | Submit delivery outcome and POD |
| POST | `/v1/assignments/{id}/incidents` | Record an incident or failed delivery |
| POST | `/v1/driver/location/batches` | Upload signed, consented location batches |
| GET | `/v1/driver/earnings` | Read job-linked earning records |
| GET | `/v1/driver/sync/status` | Read server acknowledgement and rejected operations |

All command endpoints MUST accept an idempotency key. Evidence uploads MUST use pre-signed object-storage URLs and a server-side finalize command.

## 41.4 Driver event contracts

Driver events include `driver.verified`, `driver.availability_changed`, `driver.assignment_offered`, `driver.assignment_accepted`, `driver.assignment_released`, `vehicle.inspection_submitted`, `shipment.pickup_confirmed`, `shipment.delivery_submitted`, `shipment.delivery_confirmed`, `delivery.failed`, `driver.location_received`, `driver.earning_posted`, and `driver.device_sync_failed`.

Events MUST include event ID, event type, schema version, occurred-at timestamp, actor reference, tenant reference where applicable, correlation ID, causation ID, and a privacy classification. Consumers MUST be idempotent.

## 41.5 Offline-first rules

The Android client MUST store authorized job data, pending commands, evidence metadata, and sync outcomes in encrypted local storage. The client MAY display a locally captured action as pending. It MUST NOT display it as server-confirmed until acknowledgement is received.

Commands use a client operation ID, server idempotency key, local creation time, payload hash, and retry count. Server state wins for lifecycle transitions. Evidence is append-only. Conflicts become visible sync records that require user or dispatcher resolution.

Background location MUST be opt-in where required, disclosed in plain language, rate-limited by operational state, and stopped when the assignment or policy no longer permits it. Battery and data usage MUST be visible in support diagnostics.

## 41.6 Driver safety and privacy

The application MUST provide an emergency action that does not rely solely on network chat. It MUST distinguish platform support from local emergency services. Driver location access MUST be limited to an active operational purpose and retained according to market policy.

Raw location data MUST be restricted to authorized operations, safety, compliance, and approved analytics. Customer and driver contact details MUST be masked or proxied where possible.

---

# 42. Product Owners Workspace infrastructure

## 42.1 Product-owner scope

Product Owners includes merchants, restaurants, retailers, service providers, franchise branches, warehouses, and other organizations that offer products or services and fulfill customer orders. The workspace supports both commerce and logistics mode. Logistics-only providers MAY disable catalog and cart modules.

### Product-owner modules

| Module | Responsibilities | Key screens |
|---|---|---|
| Organization | Legal profile, verification, branches, teams, staff | Organization, branches, members |
| Storefront | Brand, storefront, hours, coverage, policies | Storefront settings, preview |
| Catalog | Products, services, variants, media, allergens, attributes | Catalog, product editor, bulk import |
| Pricing | Price books, taxes, fees, currencies, quote rules | Pricing, quote rules |
| Inventory | Stock, reservations, warehouses, transfers, low-stock rules | Inventory, warehouse, stock movement |
| Order management | New orders, preparation, cancellation, returns | Orders, order detail |
| Fulfillment | Pick-pack-ready handoff, delivery options, dispatch status | Fulfillment board |
| Promotions | Coupons, discounts, campaigns, loyalty eligibility | Promotions, campaign editor |
| Customer care | Tickets, messages, refunds, reviews, disputes | Support inbox, customer history |
| Finance | Charges, refunds, fees, payouts, invoices, reconciliation | Finance, settlements, reports |
| Workforce | Staff roles, shifts, permissions, branch scope | Members, roles, schedules |
| Analytics | Sales, fulfillment, inventory, customer, driver-linked metrics | Dashboards, reports |
| Integrations | POS, ERP, accounting, payment, delivery, webhooks | Integrations, API keys |

## 42.2 Product-owner domain model

Core entities are `merchant_organization`, `storefront`, `branch`, `team`, `staff_membership`, `catalog`, `catalog_item`, `product_variant`, `service_offering`, `product_media`, `price_book`, `tax_rule`, `inventory_location`, `stock_item`, `stock_reservation`, `stock_movement`, `customer_order`, `order_item`, `fulfillment_task`, `promotion`, `coupon`, `return_request`, `refund_request`, `merchant_invoice`, `merchant_payout`, `review`, and `integration_connection`.

A product is not a shipment. An order item is not a delivery job. A stock reservation is not proof that a product has been handed to a driver. These distinctions MUST remain explicit in the data model and API contracts.

## 42.3 Product-owner order and fulfillment flow

```text
CATALOG_DRAFT
  -> PUBLISHED
  -> PAUSED
  -> ARCHIVED

ORDER_PENDING
  -> ACCEPTED
  -> PREPARING
  -> READY_FOR_HANDOFF
  -> HANDED_TO_CARRIER
  -> DELIVERED

Alternative outcomes:
REJECTED, CANCELLED, PARTIALLY_FULFILLED, RETURN_REQUESTED, REFUNDED, DISPUTED
```

The Product Owners Workspace may confirm an order only after catalog, price, tax, stock, serviceability, and payment-policy checks pass. The fulfillment handoff creates or links a shipment. The shipment creates delivery jobs only when dispatch rules permit.

## 42.4 Product-owner APIs

| Method | Endpoint | Purpose |
|---|---|---|
| GET | `/v1/merchant/storefront` | Read the active storefront and publication state |
| POST | `/v1/merchant/catalog/items` | Create a product or service item |
| PATCH | `/v1/merchant/catalog/items/{id}` | Update a draft or permitted published field |
| POST | `/v1/merchant/catalog/items/{id}/publish` | Publish after validation |
| GET | `/v1/merchant/inventory` | Read stock and reservation state |
| POST | `/v1/merchant/inventory/adjustments` | Record an authorized stock adjustment |
| GET | `/v1/merchant/orders` | List authorized orders |
| POST | `/v1/merchant/orders/{id}/accept` | Accept an order |
| POST | `/v1/merchant/orders/{id}/reject` | Reject with policy reason |
| POST | `/v1/merchant/orders/{id}/ready` | Mark order ready for handoff |
| POST | `/v1/merchant/orders/{id}/fulfill` | Create or confirm fulfillment handoff |
| POST | `/v1/merchant/orders/{id}/refund-requests` | Request an eligible refund |
| GET | `/v1/merchant/finance/settlements` | Read merchant settlement records |
| POST | `/v1/merchant/integrations/webhooks/test` | Validate an integration endpoint |

## 42.5 Product-owner event contracts

Product-owner events include `merchant.verified`, `storefront.published`, `catalog.item.published`, `catalog.item.paused`, `inventory.stock_adjusted`, `inventory.stock_reserved`, `inventory.stock_released`, `order.created`, `order.accepted`, `order.rejected`, `order.ready_for_handoff`, `fulfillment.created`, `fulfillment.handed_to_carrier`, `promotion.activated`, `refund.requested`, `merchant.payout_posted`, and `integration.webhook_failed`.

Events MUST not include payment credentials, unnecessary customer personal data, or raw driver location. Consumers receive resource references and retrieve authorized details through APIs.

## 42.6 Inventory and warehouse requirements

The first release supports stock quantities, reservations, adjustments, low-stock alerts, basic warehouse locations, receiving, staging, picking, packing, and handoff. Full warehouse optimization, labor planning, advanced slotting, and stock valuation remain optional extensions.

Inventory changes MUST be recorded as movements with reason, actor, source, destination where relevant, quantity, unit, timestamp, and correlation ID. Direct overwriting of stock without a movement record is prohibited.

## 42.7 Merchant security and financial controls

Merchant staff permissions MUST separate catalog editing, order handling, refund approval, payout viewing, integration administration, and organization administration. High-risk actions SHOULD require step-up authentication.

The platform records payment state and merchant obligations. External providers remain responsible for payment instrument custody unless a separately approved payment architecture is introduced. Financial corrections use immutable adjustment or reversal entries.

---

# 43. Customer Buyers Workspace infrastructure

## 43.1 Customer workspace product surface

Customer Buyers supports consumers, business buyers, delegated employees, recipients, and authorized guests. It provides commerce and logistics journeys through a common account and order model.

### Customer modules

| Module | Responsibilities | Key screens |
|---|---|---|
| Account | Profile, security, addresses, preferences, consent | Account, settings, privacy |
| Organization buying | Business profile, members, approval rules, cost centers | Business account, members |
| Discovery | Search, categories, maps, filters, recommendations | Home, search, results |
| Product and service detail | Price, availability, restrictions, delivery terms | Detail, reviews |
| Cart and request | Cart, cargo request, saved items, quote request | Cart, request builder |
| Checkout | Address, delivery option, tax, payment, terms | Checkout, confirmation |
| Orders | Order history, returns, invoices, receipts | Orders, order detail |
| Tracking | Shipment timeline, ETA, last-known location, POD | Tracking, delivery detail |
| Communication | Notifications, masked messaging, support | Inbox, support |
| Reviews and loyalty | Ratings, reviews, rewards, referrals | Reviews, rewards |
| Privacy and data | Consent, export, deletion, communication settings | Privacy center |

## 43.2 Customer domain model

Core entities are `customer_profile`, `buyer_organization`, `buyer_membership`, `saved_address`, `cart`, `cart_item`, `quote_request`, `customer_order`, `order_item`, `payment_intent`, `delivery_address`, `shipment_view`, `notification_preference`, `review`, `loyalty_account`, `support_case`, `consent_record`, and `privacy_request`.

A customer-facing shipment view is a restricted projection. It MUST not expose internal dispatch notes, driver documents, precise location data beyond policy, or other customers’ information.

## 43.3 Customer ordering flow

```text
BROWSING
  -> CART_CREATED
  -> CHECKOUT_STARTED
  -> PAYMENT_REQUIRES_ACTION
  -> ORDER_SUBMITTED
  -> ORDER_CONFIRMED
  -> FULFILLMENT_IN_PROGRESS
  -> SHIPPED
  -> DELIVERED

Alternative outcomes:
PAYMENT_FAILED, ORDER_REJECTED, CANCELLED, RETURN_REQUESTED,
PARTIALLY_REFUNDED, REFUNDED, DISPUTED
```

A logistics request MAY bypass the cart and create a quote request. A commerce order MAY contain one or more products and produce one or more fulfillment shipments. The customer interface MUST make that relationship visible.

## 43.4 Customer APIs

| Method | Endpoint | Purpose |
|---|---|---|
| GET | `/v1/customer/home` | Read personalized authorized summaries |
| GET | `/v1/discovery/search` | Search published and serviceable items |
| GET | `/v1/catalog/items/{id}` | Read a product or service detail |
| POST | `/v1/customer/carts` | Create a cart |
| POST | `/v1/customer/carts/{id}/items` | Add an item after availability validation |
| POST | `/v1/customer/quote-requests` | Create a logistics or service request |
| POST | `/v1/customer/checkout-sessions` | Create an idempotent checkout session |
| POST | `/v1/customer/orders` | Confirm an order after payment policy checks |
| GET | `/v1/customer/orders` | List customer orders |
| GET | `/v1/customer/orders/{id}` | Read an authorized order projection |
| GET | `/v1/customer/shipments/{id}/tracking` | Read tracking and milestone data |
| POST | `/v1/customer/orders/{id}/support-cases` | Open a support case |
| POST | `/v1/customer/orders/{id}/reviews` | Submit a permitted review |
| POST | `/v1/customer/privacy/export` | Request a data export |

## 43.5 Customer event contracts

Customer events include `customer.registered`, `customer.address_saved`, `cart.created`, `cart.item_added`, `quote_request.submitted`, `checkout.started`, `payment.authorized`, `order.submitted`, `order.confirmed`, `order.cancelled`, `shipment.tracking_updated`, `shipment.delivered`, `review.submitted`, `support.case_opened`, and `privacy.export_requested`.

Customer events MUST use privacy-minimized payloads. Marketing and recommendation events require consent or a documented lawful basis under the applicable market configuration.

## 43.6 Customer payment and refund rules

Checkout MUST show currency, taxes, fees, delivery charges, cancellation policy, and quote validity before confirmation. Payment submission MUST be idempotent. The user interface MUST distinguish payment authorization, capture, settlement, refund request, and completed refund.

Payment instruments are handled by an approved external provider or a separately authorized payment module. Card data MUST NOT be stored in DDI application databases. Receipts and invoices may contain masked payment references.

## 43.7 Customer privacy and accessibility

Customers MUST be able to review consent, communication preferences, saved addresses, active sessions, data export status, and account deletion options. Data deletion MUST follow legal retention requirements for orders, payments, tax records, fraud controls, and audit evidence.

The customer interface MUST support keyboard navigation on web, screen readers, sufficient contrast, scalable text, reduced motion, clear validation, accessible status announcements, and responsive layouts for phones, tablets, and foldable devices.

---

# 44. Cross-workspace order-to-delivery contract

## 44.1 Canonical lifecycle

```text
Customer Buyer
  DISCOVERS -> REQUESTS OR CARTS -> CHECKOUTS -> CONFIRMS ORDER

Product Owner
  ACCEPTS -> PREPARES -> PACKS -> HANDS OFF -> MONITORS FULFILLMENT

Shared Core
  CREATES SHIPMENT -> CREATES DELIVERY JOB -> DISPATCHES ASSIGNMENT

Delivery Driver
  ACCEPTS -> INSPECTS -> PICKS UP -> TRANSPORTS -> DELIVERS OR REPORTS FAILURE

Shared Core
  VALIDATES POD -> UPDATES SHIPMENT -> POSTS FINANCE -> NOTIFIES PARTICIPANTS
```

## 44.2 Cross-workspace state authority

| State | Authoritative command owner | Other workspace behavior |
|---|---|---|
| Catalog publication | Product Owner or policy service | Customer sees only published state; driver sees job cargo snapshot |
| Order acceptance | Product Owner | Customer sees status; driver sees no order controls unless assigned |
| Payment status | Payment adapter and finance service | Customer sees payment projection; owner sees settlement projection |
| Shipment status | Shipment service and authorized execution commands | Owner and customer receive projections |
| Assignment status | Dispatch and driver command services | Owner monitors; customer sees only permitted delivery status |
| POD acceptance | Shipment/POD service | Driver submits evidence; owner and customer see approved result |
| Refund decision | Policy-authorized finance or owner workflow | Customer sees request and result; driver has no access |

## 44.3 Idempotency and consistency

Every cross-workspace command MUST support idempotency. Domain events use at-least-once delivery and idempotent consumers. The transactional outbox pattern SHOULD be used for state changes that publish events.

Strong consistency is required for authorization, order confirmation, stock reservation, assignment reservation, payment intent creation, and lifecycle transitions. Eventual consistency is acceptable for search indexing, dashboards, recommendations, notifications, and non-critical projections.

## 44.4 Data minimization

Each workspace receives the minimum fields required for its task. Shared identifiers are stable opaque IDs. Personal data, financial data, precise location, and operational notes require explicit field-level authorization. Exports and analytics views MUST apply the same tenant, branch, purpose, and retention controls as interactive screens.

---

# 45. Shared API, integration, and infrastructure standards

## 45.1 API standards

All public and workspace APIs MUST be versioned, documented with OpenAPI, protected by authentication and authorization, and covered by contract tests. APIs MUST use consistent pagination, filtering, sorting, error codes, correlation IDs, request IDs, and idempotency semantics.

REST is the default command and resource interface. GraphQL MAY be used for authorized read aggregation where it reduces client round trips without weakening field-level authorization. WebSocket or SSE MAY deliver live status updates; clients MUST handle disconnection and stale data.

## 45.2 Integration standards

External integrations include payment providers, maps, geocoding, push delivery, email, SMS, identity providers, accounting, ERP, CRM, POS, shipping, and monitoring services. Each integration MUST have an adapter boundary, credential isolation, timeout, retry policy, circuit breaker, webhook verification, replay handling, health check, and manual recovery procedure.

No external provider is treated as the sole system of record for DDI business state. Provider references and raw statuses are retained only when necessary for reconciliation, support, compliance, and debugging.

## 45.3 Cloud and deployment baseline

The default deployment path is a containerized modular monolith with separate API, worker, scheduler, realtime gateway, and administrative processes. PostgreSQL/PostGIS, Redis, object storage, a message broker, CDN, WAF, secrets manager, centralized logs, traces, metrics, and alerting are required production building blocks.

Kubernetes, serverless workers, edge execution, multi-region deployment, and sharding remain scaling options. They MUST be introduced through capacity evidence and ADRs rather than by default complexity.

## 45.4 Security baseline

The platform MUST implement TLS in transit, encryption at rest, secret rotation, least privilege, tenant isolation, secure sessions, CSRF protection where applicable, input validation, output encoding, dependency scanning, SAST, DAST, SCA, vulnerability management, rate limiting, abuse detection, audit logging, and incident response.

Payment systems MUST follow the approved PCI scope. Personal data processing MUST follow the applicable privacy and data-protection configuration. Biometric authentication on Android is a local device unlock signal and MUST NOT be treated as a server-side identity proof without an approved identity-verification design.

## 45.5 Observability standards

Every request, job, event, payment transition, synchronization operation, and external integration call MUST be traceable through correlation and causation identifiers. Dashboards MUST cover API latency, error rates, queue lag, event age, database health, sync failure rate, location freshness, notification delivery, payment reconciliation, and workspace-specific business KPIs.

Alerts MUST have an owner, severity, threshold, runbook, escalation policy, and suppression rule. Logs MUST exclude secrets, full payment credentials, and unnecessary personal data.

---

# 46. Data architecture for the three workspaces

## 46.1 Canonical bounded contexts

| Context | Main aggregates | Primary consumers |
|---|---|---|
| Identity and access | User, session, device, membership, role | All |
| Organization and tenancy | Organization, branch, team, tenant policy | Product owner, driver operations |
| Catalog and discovery | Catalog, item, variant, service, price book | Product owner, customer |
| Commerce | Cart, order, order item, promotion, return | Product owner, customer |
| Inventory and fulfillment | Stock item, reservation, warehouse task, handoff | Product owner, driver |
| Logistics execution | Shipment, stop, job, assignment, route, POD | Driver, product owner, customer |
| Payments and ledger | Payment intent, charge, refund, ledger entry, payout | All according to role |
| Communication | Conversation, message, notification, template | All |
| Support and disputes | Case, evidence, resolution | All according to role |
| Analytics and reporting | Event, metric definition, report, export | Product owner, platform operations |
| Compliance and privacy | Document, verification case, consent, privacy request | All according to purpose |

## 46.2 Storage rules

Transactional aggregates use PostgreSQL. Geospatial records use PostGIS. Redis is for bounded-lived cache, locks, rate limits, and queue support. Object storage is for validated files, images, signatures, and evidence. Search indexes are projections and are rebuilt from authoritative data.

Every tenant-owned table MUST have tenant scope directly or through a mandatory parent. Tables containing personal data MUST identify retention class and deletion behavior. Financial records and audit evidence are append-only or correction-by-reversal.

## 46.3 Analytics and data governance

Product-owner analytics include sales, conversion, stock, fulfillment, refunds, margins where permitted, branch performance, and delivery performance. Driver analytics include completion, on-time rate, failed delivery, route duration, inspection defects, and earnings. Customer analytics include order history, service usage, support outcomes, and consented engagement.

Metric definitions MUST be versioned. Personal data MUST be minimized or pseudonymized in analytical stores. Exports MUST record requester, purpose, filters, fields, time, and expiry.

---

# 47. Frontend and design-system requirements

## 47.1 Shared design system

All three workspaces use shared design tokens, typography, color, spacing, elevation, status semantics, form validation, tables, cards, dialogs, maps, timelines, empty states, loading states, error states, permission states, and notification patterns.

The driver app uses Material Design 3 and Jetpack Compose. Product-owner and customer web clients use the same token source and component contract. Responsive behavior MUST cover phones, tablets, foldables, desktop screens, and approved Android large-screen devices.

## 47.2 Workspace-specific interaction rules

- Driver screens prioritize one-handed use, large targets, low-distraction task flow, voice or scan shortcuts where approved, and clear offline status.
- Product-owner screens prioritize dense information, filters, bulk actions, keyboard use, table exports, branch scope, and operational queues.
- Customer screens prioritize progressive disclosure, price clarity, trust signals, accessible checkout, responsive tracking, and low-friction support.

All workspaces MUST include loading, empty, partial-data, stale-data, permission-denied, validation-error, retry, offline, and server-rejected states. A successful local action MUST not be styled as a server-confirmed action until confirmation exists.

## 47.3 Navigation and deep links

Deep links MUST resolve through server authorization and active workspace context. A deep link to a product, order, shipment, assignment, support case, or document MUST show a safe not-found or access-denied result without disclosing whether an unauthorized resource exists.

---

# 48. Testing and acceptance matrix

## 48.1 Shared test layers

| Layer | Required coverage |
|---|---|
| Unit | Domain rules, pricing, eligibility, state transitions, permissions |
| Integration | Database transactions, outbox, payment adapters, storage, notifications |
| Contract | OpenAPI, event schemas, webhook signatures, mobile/server compatibility |
| Security | Authentication, authorization, tenant isolation, abuse, secrets, dependency risk |
| UI | Accessibility, responsive layouts, form validation, lifecycle states |
| End-to-end | Buyer order through owner fulfillment through driver POD |
| Offline | Queue, retry, conflict, evidence upload, stale data, app restart |
| Performance | Search, checkout, dispatch, tracking, dashboards, batch location upload |
| Resilience | Provider outage, queue delay, duplicate events, database failover, rollback |

## 48.2 Critical end-to-end scenarios

1. A customer searches a service, submits a request, receives a quote, confirms payment, and creates an order.
2. A product owner accepts the order, reserves stock, prepares the order, and hands it to a shipment.
3. Dispatch assigns a qualified driver and rejects an ineligible driver or vehicle.
4. The driver accepts the assignment, loses connectivity, records pickup and POD offline, then synchronizes.
5. The server rejects a stale or duplicate operation without corrupting shipment state.
6. The customer sees last-known tracking, delivery completion, permitted evidence, and receipt.
7. A failed delivery creates an exception and does not transition to delivered.
8. A refund request moves through authorization, provider result, ledger adjustment, and customer notification.
9. A branch-scoped product owner cannot view another branch’s orders or inventory.
10. A customer cannot access another customer’s order through a guessed ID or deep link.

## 48.3 Workspace acceptance gates

A workspace is not ready for release until its critical journeys work on supported devices and browsers, all high-risk commands are idempotent, authorization tests pass, audit records exist, offline and stale states are understandable, notifications are observable, and rollback procedures are rehearsed.

---

# 49. Delivery roadmap for the three-workspace expansion

## 49.1 Phase W0 — Decisions and contracts

Approve launch markets, legal model, workspace names, payment custody boundary, product-owner categories, driver eligibility, customer account model, language set, data retention, and initial commerce scope. Freeze canonical IDs, event envelope, API error model, and design tokens.

## 49.2 Phase W1 — Shared core

Deliver identity, organizations, tenant isolation, authorization, workspace resolution, audit, documents, files, notifications, API gateway, PostgreSQL/PostGIS, migrations, observability, feature flags, and market configuration.

## 49.3 Phase W2 — Product-owner foundation

Deliver organization and branch setup, staff roles, storefront, catalog, products and services, price books, basic inventory, order queue, acceptance, preparation, and fulfillment handoff.

## 49.4 Phase W3 — Customer buyer foundation

Deliver discovery, service and product detail, saved addresses, cart or quote request, checkout, payment adapter, order history, receipts, support case creation, and consent center.

## 49.5 Phase W4 — Driver execution

Deliver driver verification, vehicle registry, availability, dispatch, assignment acceptance, pickup, navigation, POD, incidents, earnings, push notifications, and encrypted offline synchronization.

## 49.6 Phase W5 — Cross-workspace operations

Connect product-owner order fulfillment to shipments, shipments to driver jobs, driver events to customer tracking, and finance to owner and customer projections. Add reconciliation, dashboards, support escalation, and operational runbooks.

## 49.7 Phase W6 — Extensions and scale

Add optional subscriptions, loyalty, recommendations, advanced promotions, multi-warehouse operations, enterprise integrations, AI-assisted support, route optimization, partner APIs, multi-region deployment, and advanced analytics only after the core reliability and compliance gates pass.

---

# 50. Open decisions for approval

1. Which launch markets and legal entities are in scope for the first release?
2. Which product-owner categories are enabled at launch: restaurant, retail, marketplace seller, service provider, or all approved categories?
3. Is commerce enabled together with logistics, or is logistics-only the first production mode?
4. Which payment methods, currencies, taxes, refunds, and payout providers are approved?
5. Which driver categories, vehicle types, documents, and background-location rules apply in each market?
6. Which customer tracking precision and POD evidence are permitted for each service type?
7. Which languages are enabled at launch? Hebrew MUST remain excluded from the interface language list.
8. Which integrations are mandatory: POS, ERP, CRM, accounting, maps, identity, payment, notification, and shipping providers?
9. Which analytics are operational, which are product analytics, and which require explicit customer or driver consent?
10. Which optional modules are feature-flagged for later delivery?

---

# 51. Part III release status

Part III is a review draft. It establishes ownership boundaries and implementation contracts for the Delivery Drivers, Product Owners, and Customer Buyers workspaces. It does not approve a market, payment custody model, legal policy, or production launch. Each unresolved decision in Section 50 requires an owner, target date, decision record, and downstream impact assessment before the affected phase gate can close.

---

## Appendix E — Workspace traceability seed

| Capability catalog family | Shared Core | Driver | Product owner | Customer buyer |
|---|---:|---:|---:|---:|
| Enterprise and solution architecture | Yes | Uses | Uses | Uses |
| Android and Kotlin | Platform SDK | Primary | Optional staff app | Optional buyer app |
| Web and PWA | Platform shell | Fallback | Primary | Primary |
| UI/UX and design systems | Shared tokens | Task UI | Operations UI | Commerce UI |
| API, REST, GraphQL, WebSocket | Primary | Uses | Uses | Uses |
| Databases, cache, search, storage | Primary | Local plus server | Uses | Uses |
| IAM, RBAC, ABAC, tenant isolation | Primary | Driver scope | Organization scope | Account scope |
| Payments, ledger, payouts | Primary | Earnings | Merchant settlement | Checkout and refunds |
| Catalog and inventory | Shared contracts | Job snapshot | Primary | Discovery view |
| Cart, checkout, orders | Shared contracts | No ownership | Fulfillment | Primary |
| Dispatch, GPS, maps, geofencing | Primary | Execution | Planning and monitoring | Tracking view |
| POD, signatures, barcode, camera | Evidence service | Primary capture | Review | View when permitted |
| Chat, push, email, SMS | Primary | Dispatcher and safety | Customer and staff | Customer and support |
| Analytics and BI | Governance | Performance | Commercial and operations | Personal history |
| AI and automation | Guardrails | ETA and support assist | Forecasting and support assist | Search and support assist |
| Cloud, DevOps, monitoring, DR | Primary | Client diagnostics | Workspace operations | Service reliability |
| Testing, documentation, release | Shared governance | Mobile track | Web/operations track | Web/consumer track |
| Internationalization and localization | Primary | Device and workflow | Business and market | Buyer and checkout |

## Appendix F — Minimum resource authorization table

| Resource | Driver | Product owner | Customer buyer |
|---|---|---|---|
| Own profile | Read/write permitted fields | Read/write permitted fields | Read/write permitted fields |
| Organization | Related operational read | Tenant-admin read/write | Buyer organization only |
| Catalog item | Assigned-job snapshot | Create/read/write by scope | Read published projection |
| Inventory | No access | Read/write by branch role | Availability projection only |
| Order | Assigned-job reference | Read/write by branch role | Own order or delegated business order |
| Shipment | Assigned shipment | Related shipment | Own or explicitly shared shipment |
| Assignment | Own assignment | Dispatch scope | No direct access |
| POD | Submit own evidence | Review authorized evidence | View permitted evidence |
| Payment | Earnings projection | Settlement and refund scope | Own payment projection |
| Driver location | Own device status | Operational need-to-know | Policy-limited ETA/location |
| Support case | Own cases and assigned cases | Tenant support scope | Own cases |
| Audit log | Own security and action history | Tenant-scoped permitted logs | Own account activity |
