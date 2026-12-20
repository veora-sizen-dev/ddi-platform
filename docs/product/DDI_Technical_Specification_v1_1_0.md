# Delivery Drivers Infrastructure (DDI)
## Technical Specification v1.0

**Document ID:** DDI-TS-001  
**Version:** 1.0.0-draft  
**Status:** Review Draft — Not Approved for Implementation  
**Source Blueprint:** DDI-ARCH-BP-001, Expanded Workspace Blueprint v1.1  
**Product Scope:** Global Logistics Platform / Universal Cargo  
**Architecture Style:** API-First, Domain-Driven Design, Modular Monolith, Event-Driven Integration  
**Primary Clients:** Web Workspaces and Native Android Driver Application  
**Prepared For:** Product, Architecture, Engineering, QA, Security, and Operations Review

---

## Document Control

### Revision History

| Version | Date | Change | Status |
|---|---|---|---|
| 1.0.0-draft | 2026-12-20 | Initial technical specification derived from the expanded workspace blueprint | Review required |
| 1.1.0-draft | 2026-12-20 | Part II injected (Sections 26-38, Appendices A-D): three-block blueprint, gap register, phased roadmap, Play/testing/release tracks. Part I unchanged. | Review required |

> **Part II Notice (v1.1.0-draft):** Sections 1-25 below are the unchanged v1.0.0-draft text. All expansion content was added after Section 25 as Part II, under the injection protocol in Section 26.2. The "End of Document" marker in Section 25 closes Part I only.

### Normative Language

The terms **MUST**, **MUST NOT**, **SHOULD**, **SHOULD NOT**, and **MAY** express requirement strength. A requirement marked MUST is mandatory for conformance. A SHOULD requirement may be deferred only with a documented rationale and an approved Architecture Decision Record (ADR).

### Intended Reviewers

- Product Owner: product scope, user journeys, commercial rules, and release priorities.
- Solution Architect: domain boundaries, data model, integration design, and deployment topology.
- Backend Lead: APIs, persistence, transactions, events, and authorization enforcement.
- Web Lead: Business and Customer workspace contracts and interaction states.
- Android Lead: driver workflows, offline behavior, background execution, and location permissions.
- Security Lead: identity, tenant isolation, privacy, threat model, and auditability.
- QA Lead: acceptance criteria, test coverage, reliability, and release gates.
- Operations Lead: monitoring, recovery, support, and operational readiness.

---

# 1. Purpose and Scope

## 1.1 Purpose

This document converts the DDI Expanded Workspace Blueprint into a reviewable product and technical specification. It defines screen-level behavior, principal user journeys, authorization rules, a logical relational data model, API contracts, domain event contracts, non-functional requirements, and measurable acceptance criteria.

The specification is intended to become the baseline for implementation planning only after the product and architecture decisions listed in Section 19 are reviewed and approved.

## 1.2 Product Summary

DDI is a multi-tenant logistics infrastructure connecting service owners, independent service providers, drivers, customers, commercial buyers, merchants, and internal platform operators. The platform supports service discovery, cargo requests, quotations, bookings, shipment execution, driver dispatch, fleet operations, tracking, proof of delivery, financial records, and governance.

The platform consists of:

1. **Services Owners Workspace** — business configuration and logistics operations.
2. **Delivery Drivers Workspace** — mobile-first assignment and delivery execution.
3. **Customers and Buyers Workspace** — service discovery, cargo requests, booking, tracking, payments, and optional commerce.
4. **Platform Administration Workspace** — internal verification, policy, compliance, support escalation, and system governance.
5. **Shared Platform Core** — identity, tenancy, authorization, cargo, orders, shipments, pricing, payments, documents, messaging, notifications, and integrations.

## 1.3 In Scope for the Initial Product Baseline

- User accounts, sessions, organization membership, and workspace context.
- Organization onboarding and verification workflow.
- Service provider profiles and service catalog.
- Cargo request creation and validation.
- Quotations, booking, and order lifecycle.
- Shipment creation and lifecycle.
- Driver and vehicle registry.
- Manual and semi-automated dispatch.
- Native Android driver assignment execution.
- Pickup, transit, delivery, failed delivery, and proof-of-delivery workflows.
- Basic tracking and operational notifications.
- Document management and audit logging.
- Foundational financial records and payment-provider adapter boundaries.
- Multi-tenant data isolation and administrative governance.

## 1.4 Explicitly Deferred or Optional

The following capabilities are designed for future extensibility but are not mandatory for the first production release unless separately approved:

- Full e-commerce storefront, shopping cart, product inventory, and seller order management.
- Automated optimization across large fleets and multi-depot networks.
- Full Warehouse Management System (WMS).
- Full Enterprise Resource Planning (ERP) functionality.
- Cross-border customs brokerage and automated customs filing.
- Regulated or hazardous cargo execution in markets without validated legal and operational controls.
- Escrow, stored-value accounts, or custody of customer funds.
- Advanced AI-based pricing or dispatch decisions.
- Global rollout across all countries at initial launch.

## 1.5 Out of Scope

- Manufacturing and product lifecycle management.
- General-purpose accounting ledger replacement.
- Vehicle telematics hardware manufacturing.
- Legal determination of cargo permissibility without country-specific expert validation.
- Guaranteeing map, traffic, geocoding, or mobile network availability from external providers.

---

# 2. Baseline Assumptions and Decisions

The following baseline is used to make this specification internally consistent. These items remain **proposed assumptions** until approved by the Product Owner.

| Decision | Proposed Baseline | Rationale | Approval Status |
|---|---|---|---|
| Application distribution | Three specialized workspaces; web-first for Business and Customer, native Android for Driver | Separates operational needs while reducing initial client duplication | Pending |
| Provider eligibility | Hybrid: registered organizations and independent providers/drivers | Supports a wider supply network; verification differs by provider type and market | Pending |
| Customer scope | Logistics Core first; Commerce Extension remains modular and disabled by default | Keeps initial product focused on logistics execution | Pending |
| Backend architecture | Modular Monolith with separately deployable API and worker processes | Simplifies deployment while preserving module boundaries | Proposed |
| API style | Versioned REST APIs; asynchronous domain events; WebSocket/SSE for selected live updates | Broad client compatibility and clear contracts | Proposed |
| Primary persistence | PostgreSQL with PostGIS | Transactional relational data and spatial queries | Proposed |
| Driver offline model | Local durable queue with server-authoritative validation and conflict handling | Required for intermittent connectivity | Proposed |
| Initial dispatch | Manual and assisted dispatch; automated dispatch behind feature flag | Allows operational validation before automation | Pending |
| Financial custody | External payment provider; DDI records payment state and ledger entries, but does not custody funds unless legally approved | Reduces regulatory and operational risk | Pending |

## 2.1 Launch Market Configuration

The first launch country, supported currencies, payment methods, transport categories, languages, and applicable document rules MUST be configured before production launch. The architecture is global-capable, but production availability MUST be enabled country by country through a market configuration process.

## 2.2 Product Modes

- **Logistics Mode:** required baseline capability.
- **Commerce Mode:** optional feature module. Commerce entities MUST NOT be required by logistics-only flows.
- **Independent Provider Mode:** available only where market policy permits and after the required verification checks.

---

# 3. Actors, Tenancy, and Workspace Context

## 3.1 Core Actors

| Actor | Description | Primary Workspace |
|---|---|---|
| Organization Owner | Owns or legally controls a service provider organization | Services Owners |
| Organization Administrator | Manages organization setup and membership | Services Owners |
| Operations Manager | Oversees service execution and operational performance | Services Owners |
| Dispatcher | Assigns delivery jobs and coordinates active work | Services Owners |
| Fleet Manager | Manages vehicles, inspections, and availability | Services Owners |
| Driver Manager | Maintains driver qualifications and schedules | Services Owners |
| Finance Manager | Reviews invoices, payments, commissions, and settlements | Services Owners |
| Independent Provider | Offers services without a conventional organization, where permitted | Services Owners |
| Company Driver | Executes jobs for one or more authorized organizations | Driver |
| Independent Driver | Accepts eligible work under an independent provider profile | Driver |
| Customer | Requests transport for personal or business needs | Customer |
| Business Buyer | Requests logistics services on behalf of a business | Customer |
| Merchant | Lists products in the optional Commerce Extension | Customer / Commerce |
| Recipient | Receives cargo and confirms delivery | Secure recipient flow |
| Platform Operator | Performs internal verification and governance operations | Platform Administration |
| Support Agent | Handles customer, provider, or driver support cases | Platform Administration |

## 3.2 Identity and Membership Rules

1. A person MUST have one canonical user identity, even when participating in multiple organizations or workspaces.
2. Organization membership MUST be represented independently from a global user role.
3. A user MAY hold different roles in different organizations.
4. A driver MUST have a driver profile before accepting delivery jobs.
5. A user MAY have a customer profile without an organization.
6. A business customer MUST use an organization or business account context when managing multiple employees or delegated purchasing.
7. The active organization and workspace context MUST be explicit and validated on every protected request.
8. A client-provided organization identifier MUST NOT be trusted without membership and resource authorization checks.

## 3.3 Tenant Isolation

Every organization-owned record MUST contain an organization or tenant scope, directly or through a mandatory parent relationship. Backend data access MUST enforce tenant scope. Database row-level security MAY be used as defense in depth, but MUST NOT replace application authorization.

Cross-tenant reads are prohibited unless an explicit platform-level workflow authorizes a limited disclosure, such as a customer viewing a provider's published service profile or an authorized participant viewing a shipment shared with them.

## 3.4 Workspace Resolution

The backend resolves the workspace context using:

- Authenticated user ID.
- Active workspace type.
- Active organization ID, when applicable.
- Membership status.
- Active role and permission set.
- Organization branch/team scope.
- Market and feature configuration.
- Resource-specific relationship checks.

The UI MAY hide unavailable modules, but all decisions MUST be repeated on the server.

---

# 4. Information Architecture and Screen Specifications

## 4.1 Global Workspace Shell

### SH-GEN-001 — Workspace Entry and Context Resolver

**Purpose:** Route an authenticated user to an authorized workspace and context.

**Entry Conditions:** Valid authenticated session.

**Primary Components:** Workspace cards, organization selector, invitation status, default workspace indicator, account menu.

**User Actions:** Select workspace, select organization, accept invitation, view account security settings.

**System Behavior:** Resolve authorized memberships; display only accessible workspaces; require explicit organization selection when multiple organizations are available; persist the active context as a preference but revalidate it on every server request.

**States:** Loading, no workspace membership, one available workspace, multiple workspaces, pending invitation, suspended membership, access denied.

**Acceptance:** A user cannot enter a workspace without an active membership or explicit customer access context. Switching organizations MUST refresh all organization-scoped data and discard stale client cache.

### SH-GEN-002 — Global Navigation and Search

**Purpose:** Provide context-aware navigation and search.

**Components:** Navigation menu, global search field, recent resources, notification indicator, task center, help entry.

**Search Scope:** Only resources authorized for the active user and workspace.

**Behavior:** Search MUST support exact identifier lookup and safe text search. Results MUST indicate resource type and relevant context without exposing protected metadata.

**Acceptance:** Directly opening a search result URL MUST perform the same authorization checks as opening the resource from its parent list.

### SH-GEN-003 — Notification Center

**Components:** Notification list, unread filter, category filter, notification preferences.

**Actions:** Open related resource, mark read, mark all read, configure channels.

**Acceptance:** Notifications MUST NOT disclose sensitive cargo, financial, or personal data beyond what the recipient can access in the linked resource.

### SH-GEN-004 — Document Center

**Components:** Document list, document type, owner, status, expiry date, verification status, upload and download actions.

**Actions:** Upload, replace version, submit for verification, view verification history, download when authorized.

**Rules:** Original document versions MUST remain auditable. New uploads create new versions. Malware scanning and MIME/content validation MUST complete before a document is made available to other users.

## 4.2 Services Owners Workspace Screens

### SO-001 — Business Overview Dashboard

**Purpose:** Show role-scoped operational health and actionable work.

**Widgets:** Order funnel, active shipments, pending quotations, unassigned jobs, driver availability, fleet availability, delayed shipments, failed deliveries, revenue summary, settlement alerts, expiring documents.

**Filters:** Date range, branch, service, region, status.

**Actions:** Open related queue, export permitted report, configure personal dashboard layout.

**Data Rules:** Each widget MUST have a documented calculation, timezone, currency basis, refresh interval, and permission requirement. Revenue summaries MUST distinguish gross, net, pending, and settled amounts.

**Acceptance:** Dashboard numbers MUST reconcile with the corresponding filtered list/API for the same date range and scope.

### SO-002 — Organization Profile and Verification

**Purpose:** Maintain legal, contact, operating, and verification information.

**Fields:** Display name, legal name, organization type, registration jurisdiction, registration identifier where applicable, primary contacts, billing details, operational regions, documents.

**Actions:** Save draft, submit verification, respond to reviewer request, view verification result.

**States:** Draft, submitted, under review, changes requested, verified, rejected, suspended.

**Acceptance:** Unverified or suspended organizations MUST be prevented from publishing restricted services or accepting restricted categories according to market policy.

### SO-003 — Branches, Locations, and Teams

**Purpose:** Configure organization hierarchy and operational scopes.

**Components:** Branch tree, location map/list, team list, membership assignment.

**Actions:** Create branch, edit location, assign users, deactivate branch, configure data scope.

**Acceptance:** A branch-scoped user MUST NOT read or modify resources belonging to another branch unless explicitly granted a broader scope.

### SO-004 — Members, Roles, and Permissions

**Purpose:** Manage organization access.

**Components:** Member table, invitations, role templates, permission editor, access review log.

**Actions:** Invite, resend, revoke, suspend, change role, assign branch scope, review access.

**Rules:** The last active Organization Owner MUST NOT be removed or downgraded without a valid ownership-transfer workflow. Privileged role changes SHOULD require step-up authentication.

### SO-005 — Service Catalog

**Purpose:** Create and maintain transport service offerings.

**Fields:** Service name, category, description, coverage, cargo types, vehicle requirements, operating schedule, handling capabilities, quote mode, pricing rule, required documents, cancellation policy.

**Actions:** Create draft, preview, submit for review where required, publish, pause, archive.

**States:** Draft, pending review, published, paused, rejected, archived.

**Acceptance:** A published service MUST have valid coverage, supported cargo rules, provider eligibility, and at least one valid pricing or quotation method.

### SO-006 — Cargo and Shipment Registry

**Purpose:** Search, inspect, and manage cargo and shipment records.

**Components:** Shipment table, cargo summary, shipment detail tabs, status timeline, related order, documents, route, assigned resources, financial summary.

**Actions:** Create shipment from confirmed order, amend eligible shipment metadata, place on hold, request review, initiate return, cancel when policy permits.

**Rules:** Material changes after booking MUST trigger recalculation or re-quotation when service terms or cargo eligibility are affected. Every status transition MUST be recorded as an event.

### SO-007 — Order Management

**Purpose:** Manage incoming customer orders and service bookings.

**Views:** New, awaiting quotation, awaiting confirmation, confirmed, in progress, completed, cancelled, disputed.

**Actions:** Review request, issue quote, request information, confirm order, cancel with reason, open shipment.

**Acceptance:** An order cannot be confirmed unless an accepted quote or an explicitly authorized fixed-price booking exists.

### SO-008 — Dispatch Control Center

**Purpose:** Assign eligible drivers and vehicles to delivery jobs.

**Panels:** Unassigned jobs, eligible drivers, eligible vehicles, active workload, map, route constraints, assignment history.

**Actions:** Evaluate candidates, assign driver, assign vehicle, schedule job, release assignment, reassign, cancel assignment.

**Rules:** Dispatch MUST evaluate hard constraints before ranking soft preferences. Assignment creation MUST be atomic and idempotent. A driver cannot have overlapping incompatible jobs.

**Acceptance:** Concurrent dispatch requests for the same job MUST result in no more than one active assignment.

### SO-009 — Driver Registry and Qualification

**Purpose:** Maintain driver profiles and qualification status.

**Components:** Driver list, license categories, qualification documents, employment relationship, availability, performance, incidents.

**Actions:** Invite, verify, activate, suspend, assign organization, assign branch, configure eligible categories.

**Acceptance:** Expired or unverified mandatory documents MUST make the driver ineligible for affected jobs.

### SO-010 — Fleet and Vehicle Registry

**Purpose:** Maintain vehicle capabilities, compliance, and operational availability.

**Fields:** Vehicle type, registration, payload, dimensions, volume, equipment, temperature capability, insurance, inspection, maintenance status.

**Actions:** Register, verify, inspect, schedule maintenance, assign driver, set out of service.

**Acceptance:** A vehicle with insufficient payload, volume, required equipment, or valid documentation MUST fail eligibility evaluation.

### SO-011 — Warehouse and Handling Operations

**Purpose:** Support basic warehouse receiving, staging, and dispatch.

**Initial Capabilities:** Location registry, inbound cargo, outbound cargo, loading queue, unloading confirmation, cross-dock status.

**Exclusion:** Full stock valuation and advanced WMS optimization are outside the initial baseline.

### SO-012 — Pricing and Quotations

**Purpose:** Configure rate structures and issue customer quotations.

**Inputs:** Origin/destination, distance, weight, volume, service, vehicle, cargo handling, timing, optional insurance, applicable tax.

**Outputs:** Line-item quote, total, currency, validity, assumptions, exclusions, tax details, pricing-rule version.

**Acceptance:** Accepted quotations MUST be immutable snapshots of the applied rule version and line items. Corrections require a revised quotation.

### SO-013 — Finance and Settlement

**Purpose:** Review financial obligations and records.

**Components:** Payment status, invoices, provider earnings, driver amounts, platform fees, refunds, ledger entries, settlement batches, reconciliation.

**Rules:** Financial amounts use fixed-precision decimal types. Posted ledger entries are immutable. Corrections use reversal or adjustment entries. DDI MUST NOT claim escrow or custodial functionality unless separately licensed and approved.

### SO-014 — Customer Relationship and Support

**Purpose:** View customer history and handle service issues.

**Components:** Customer profile, orders, shipments, conversations, support tickets, reviews, disputes.

**Acceptance:** Staff access to personal data MUST be purpose-limited and auditable.

### SO-015 — Analytics and Reports

**Purpose:** Provide operational and commercial analysis.

**Metrics:** Delivery completion, on-time rate, failed delivery rate, driver utilization, vehicle utilization, quote acceptance, cost per shipment, revenue by service/branch/region.

**Rules:** Metric definitions MUST be versioned and published. Exports MUST enforce row-level permissions and apply data minimization.

## 4.3 Delivery Drivers Workspace Screens

### DR-001 — Driver Home

**Purpose:** Give the driver a concise current-work overview.

**Components:** Online state, active assignment, next job, task alerts, daily completion, earnings summary, vehicle status.

**Actions:** Go online/offline, open active job, view available work, open incident center.

**Acceptance:** Driver state MUST clearly distinguish account status, qualification status, availability status, and active assignment status.

### DR-002 — Driver Profile and Documents

**Purpose:** Maintain identity, license, qualifications, emergency contact, and payout details.

**Actions:** Update permitted profile fields, upload documents, review document status, submit renewal.

**Acceptance:** A document marked expired or rejected MUST be visibly distinguished from a pending review document.

### DR-003 — Availability and Schedule

**Purpose:** Set work availability and preferred operating periods.

**Actions:** Set online/offline, add availability windows, declare break, set service zones where permitted.

**Rules:** Availability is an input to dispatch, not proof of eligibility. Active assignment rules override conflicting availability edits.

### DR-004 — Available Jobs

**Purpose:** Present offers that the driver may legally and operationally accept.

**Job Card:** Pickup area, destination area, cargo summary, required vehicle, deadline, estimated distance/time, compensation display where authorized, offer expiry.

**Actions:** View details, accept, reject with optional reason, ask for clarification.

**Acceptance:** A stale offer or an offer no longer available MUST fail safely and explain that the offer is no longer available.

### DR-005 — Assignment Detail

**Purpose:** Present complete job instructions before acceptance and during execution.

**Sections:** Cargo, pickup, delivery, contacts, route notes, equipment, documents, time windows, earnings/compensation, safety notes.

**Acceptance:** Sensitive recipient contact details MUST be revealed only when required for the accepted job and in accordance with market policy.

### DR-006 — Vehicle Inspection

**Purpose:** Capture pre-trip checks appropriate to vehicle category.

**Actions:** Complete checklist, record defect, attach photo, mark vehicle unavailable, submit inspection.

**Acceptance:** Critical defects MUST block start of the affected trip until reviewed or cleared under an approved policy.

### DR-007 — Pickup Execution

**Purpose:** Verify pickup and cargo handover.

**Steps:** Navigate to pickup, mark arrival, verify cargo count/condition, record discrepancy, capture evidence, confirm pickup.

**Acceptance:** Pickup confirmation MUST be linked to the shipment and assignment and MUST be idempotent.

### DR-008 — Active Trip and Navigation

**Purpose:** Guide the driver through authorized route execution.

**Components:** Map, current stop, next stop, route summary, last sync time, route issue reporting, navigation handoff.

**Rules:** Map providers are external dependencies. The application MUST indicate stale route/location data and must not represent an unavailable live position as current.

### DR-009 — Delivery Confirmation and POD

**Purpose:** Capture delivery result and evidence.

**Evidence Options:** OTP, recipient name, signature, photo, timestamp, location evidence, condition notes. Evidence requirements are configurable per service and market.

**Outcomes:** Delivered, partially delivered when supported, recipient unavailable, refused, damaged, inaccessible, other failure.

**Acceptance:** A successful delivery MUST satisfy the configured evidence policy. The server MUST validate job state and actor authorization before accepting POD.

### DR-010 — Incident and Failed Delivery

**Purpose:** Record operational exceptions and request an authorized next action.

**Fields:** Reason code, description, timestamp, location when permitted, attachments, safety severity.

**Actions:** Submit incident, request dispatcher decision, follow return/retry/reassignment instruction.

**Acceptance:** A failed delivery MUST NOT automatically become DELIVERED. A new delivery attempt or return action must be represented explicitly.

### DR-011 — Earnings and Payout Records

**Purpose:** Show driver-related financial records.

**Components:** Job-linked earning items, adjustments, pending/approved/paid states, payout history.

**Acceptance:** Displayed job earnings MUST reconcile to the corresponding financial record and settlement status.

### DR-012 — Driver Messages and Safety Center

**Purpose:** Provide controlled communication and safety escalation.

**Actions:** Contact dispatcher, support, customer when authorized; submit emergency/incident alert; view safety guidance.

**Acceptance:** Emergency flows MUST NOT depend solely on chat delivery. The interface must clearly distinguish platform support from local emergency services.

### DR-013 — Offline Queue and Synchronization Status

**Purpose:** Show locally saved operations and synchronization state.

**States:** Synced, pending upload, retrying, conflict, rejected, requires user action.

**Acceptance:** A driver MUST be able to identify whether pickup/POD/incident evidence has reached the server. The client MUST NOT show a server-confirmed state before server acknowledgement.

## 4.4 Customers and Buyers Workspace Screens

### CU-001 — Customer Home

**Purpose:** Summarize requests, quotes, orders, shipments, and alerts.

**Components:** Active requests, awaiting quotes, active shipments, recent orders, saved addresses, support items.

**Acceptance:** Every card and count MUST be scoped to the active personal or business account.

### CU-002 — Account and Organization Profile

**Purpose:** Maintain personal or business customer information.

**Components:** Contact details, business profile where applicable, account members, addresses, locale, security settings.

### CU-003 — Service Discovery and Search

**Purpose:** Find providers and services that cover the requested route and cargo needs.

**Filters:** Origin, destination, cargo category, service type, schedule, provider, vehicle class, indicative price range.

**Acceptance:** Search MUST exclude unpublished, suspended, unavailable, or ineligible services from bookable results.

### CU-004 — Service Detail

**Purpose:** Explain service capabilities and restrictions before request or booking.

**Content:** Provider profile, coverage, eligible cargo, requirements, price method, estimate, cancellation conditions, insurance disclosures, ratings.

### CU-005 — Cargo Request Builder

**Purpose:** Collect complete cargo and route details.

**Steps:** Cargo category; description and quantity; weight/dimensions; handling; pickup; destination; schedule; attachments; review and submit.

**Dynamic Rules:** Fields MUST adapt to cargo type, selected service, country, and regulatory policy. Unsupported or prohibited selections MUST be blocked with a clear explanation.

**Acceptance:** Client validation improves usability; server validation is authoritative. Invalid cargo requests MUST NOT create a bookable order.

### CU-006 — Quotation Comparison

**Purpose:** Compare returned quotes on a normalized basis.

**Columns:** Provider, total price and currency, price breakdown, pickup window, delivery estimate, vehicle/service, insurance/terms, quote validity.

**Actions:** View details, request revision, accept quote, reject quote.

**Acceptance:** Comparisons MUST display currency and quote assumptions. Incompatible currencies MUST NOT be silently compared as if equal.

### CU-007 — Booking Confirmation and Checkout

**Purpose:** Confirm a selected service and complete required payment authorization.

**Steps:** Verify cargo and route summary; review quote snapshot; confirm terms; select supported payment method; submit booking.

**Acceptance:** Booking submission MUST use an idempotency key. Repeated submissions MUST NOT create duplicate orders or payment intents.

### CU-008 — My Orders

**Purpose:** List and inspect commercial/service orders.

**States:** Draft, submitted, awaiting quote, awaiting customer confirmation, confirmed, in progress, completed, cancelled, disputed.

### CU-009 — My Shipments and Timeline

**Purpose:** View shipment execution and milestones.

**Components:** Shipment status, timeline, cargo summary, provider, route, delivery ETA, exceptions, POD where available.

### CU-010 — Live Tracking

**Purpose:** Show location and milestone information that the user is authorized to access.

**Rules:** Last location timestamp MUST be visible. The map MUST distinguish live updates from last-known positions. Location precision and exposure MUST follow service and privacy policy.

### CU-011 — Payments, Invoices, and Refunds

**Purpose:** Review payment records and initiate eligible refund requests.

**Acceptance:** A refund request is not a confirmed refund. UI state must reflect provider authorization and settlement outcomes.

### CU-012 — Support, Messaging, and Disputes

**Purpose:** Resolve questions and delivery issues.

**Actions:** Open case, attach evidence, communicate with authorized participants, view case status.

### CU-013 — Optional Commerce Extension

**Purpose:** Support product discovery, seller storefronts, cart, product orders, inventory references, and linkage to logistics shipments.

**Dependency Rule:** Logistics workflows MUST function with Commerce disabled. A product is not a cargo item; the shipment contains the physical goods derived from one or more order items.

## 4.5 Platform Administration Screens

### PA-001 — Platform Operations Overview

Platform-wide service health, signup and verification queues, failed integrations, event processing lag, security alerts, and active incidents.

### PA-002 — Organization and Provider Verification

Review organization documents, request changes, approve, reject, suspend, or escalate cases. All actions require reviewer identity, reason, timestamp, and audit entry.

### PA-003 — Country and Policy Configuration

Configure supported services, cargo policies, currency, locale, document requirements, tax adapters, and effective dates. Changes MUST be versioned and auditable.

### PA-004 — Dispute and Incident Administration

View cases, evidence, communications, financial impact, and resolution. Access must be purpose-limited and audited.

### PA-005 — Integration and System Health

Monitor connectors, webhook failures, queue lag, job failures, external provider status, and operational runbooks.

---

# 5. State Machines and Lifecycle Contracts

## 5.1 Order Lifecycle

```text
DRAFT
  -> SUBMITTED
  -> AWAITING_QUOTE
  -> QUOTED
  -> AWAITING_CUSTOMER_CONFIRMATION
  -> CONFIRMED
  -> IN_PROGRESS
  -> COMPLETED

Terminal or exception states:
CANCELLED, EXPIRED, DISPUTED, REJECTED
```

Rules:

- A submitted request may move to AWAITING_QUOTE only after validation.
- A quote acceptance MUST reference a valid, unexpired quote version.
- CONFIRMED requires an accepted quote or authorized fixed-price booking.
- COMPLETED requires all required shipments/jobs to reach a completion outcome.
- Cancellation after confirmation follows the applicable cancellation and financial policy.

## 5.2 Shipment Lifecycle

```text
CREATED -> VALIDATED -> READY_FOR_ASSIGNMENT -> ASSIGNED
-> PICKUP_EN_ROUTE -> PICKED_UP -> IN_TRANSIT
-> DELIVERY_EN_ROUTE -> DELIVERED

Exception states:
ON_HOLD, DELAYED, DELIVERY_FAILED, PARTIALLY_DELIVERED,
RETURN_REQUESTED, RETURN_IN_TRANSIT, RETURNED, CANCELLED, DISPUTED
```

State transitions MUST be performed through domain commands, not direct arbitrary field updates. Every transition records actor, source state, target state, reason, timestamp, and correlation ID.

## 5.3 Delivery Job Lifecycle

```text
CREATED -> OFFERED -> ACCEPTED -> IN_PROGRESS -> COMPLETED

Alternative outcomes:
REJECTED, EXPIRED, CANCELLED, FAILED, REASSIGNMENT_REQUIRED
```

A delivery job is an operational task. It is not the same entity as an order or shipment.

## 5.4 Assignment Lifecycle

```text
PROPOSED -> RESERVED -> ACCEPTED -> ACTIVE -> COMPLETED

Alternative outcomes:
DECLINED, EXPIRED, RELEASED, CANCELLED, SUPERSEDED
```

Assignment reservation and finalization MUST use concurrency-safe transactions. A job MUST have no more than one active assignment unless a specific multi-resource assignment model is explicitly introduced.

## 5.5 Quote Lifecycle

```text
DRAFT -> ISSUED -> ACCEPTED
                 -> REJECTED
                 -> EXPIRED
                 -> SUPERSEDED
```

Issued quote snapshots are immutable. Revisions create a new quote version or quote record and retain the previous version for audit.

## 5.6 Payment Lifecycle

```text
CREATED -> REQUIRES_ACTION -> AUTHORIZED -> CAPTURED -> SETTLED
              |                  |             |
              v                  v             v
           FAILED             VOIDED       PARTIALLY_REFUNDED -> REFUNDED
```

Actual provider states vary. An adapter MUST normalize provider-specific states without discarding original provider references and raw status metadata.

## 5.7 POD Lifecycle

```text
DRAFT -> SUBMITTED -> VALIDATING -> ACCEPTED
                              -> REJECTED / REQUIRES_REVIEW
```

POD records are append-only evidence records. Corrections create linked supplemental records; existing evidence must not be silently overwritten.

---

# 6. Principal User Journeys and Workflow Contracts

## 6.1 Journey J-001 — Provider Onboarding

**Actors:** Organization Owner, Platform Verifier.

1. User creates account and verifies a configured contact method.
2. User selects organization or independent provider onboarding.
3. User enters profile, operating region, service category, and required legal details.
4. User uploads required documents.
5. Backend creates verification case and stores document references.
6. Platform verifier reviews the case.
7. Verifier approves, rejects, or requests changes with a reason code.
8. Organization status and feature entitlements are updated.
9. Owner receives an in-app notification and applicable external notification.

**Failure Paths:** Missing document, unsupported market, expired document, duplicate registration, verification rejection, suspended provider.

**Acceptance Criteria:** No restricted service can be published before required verification is complete. Re-review and appeal history remain auditable.

## 6.2 Journey J-002 — Create Service and Publish

**Actors:** Organization Owner, Service Manager, Platform Policy Engine.

1. Authorized user creates a service draft.
2. User selects service category, cargo eligibility, coverage, schedules, and service capabilities.
3. User configures a pricing method or quotation mode.
4. Backend validates provider status, service completeness, coverage, and cargo policy.
5. If review is required, service enters PENDING_REVIEW.
6. On approval, user publishes the service.
7. Search index is updated asynchronously.

**Acceptance Criteria:** A service cannot be discoverable as bookable unless it is published and satisfies current market/provider policy. Search indexing delay must not bypass authoritative booking validation.

## 6.3 Journey J-003 — Customer Cargo Request to Quote

**Actors:** Customer, Provider, Pricing Engine.

1. Customer chooses or searches for a transport service.
2. Customer completes cargo request builder.
3. Backend validates required fields, cargo eligibility, location, and schedule.
4. Customer submits request.
5. System creates a service request/order in SUBMITTED or AWAITING_QUOTE state.
6. Eligible providers receive request visibility or quote tasks according to configured matching policy.
7. Provider reviews and issues a quote.
8. Customer receives notification and compares quote details.

**Acceptance Criteria:** Request creation is idempotent; invalid or prohibited cargo is blocked; every quote includes currency, expiry, assumptions, and price breakdown.

## 6.4 Journey J-004 — Quote Acceptance and Booking

**Actors:** Customer, Provider, Payment Adapter.

1. Customer selects an unexpired quote.
2. Backend revalidates quote status, service availability, and cargo assumptions.
3. Customer confirms terms and submits booking with an idempotency key.
4. System creates booking/order confirmation transactionally.
5. If payment authorization is required, a payment intent is created through the adapter.
6. System records provider response and transitions order to the appropriate state.
7. Shipment is created or scheduled for creation according to service configuration.

**Failure Paths:** Quote expired, service paused, capacity unavailable, payment declined, provider timeout, duplicate request.

**Acceptance Criteria:** Duplicate confirmation cannot create duplicate bookings or payment intents. A payment timeout must produce a recoverable pending/unknown state, not an assumed success or failure.

## 6.5 Journey J-005 — Dispatch and Driver Acceptance

**Actors:** Dispatcher, Dispatch Engine, Driver, Vehicle Eligibility Engine.

1. Confirmed shipment produces one or more delivery jobs.
2. Dispatcher opens unassigned queue.
3. Engine evaluates hard constraints for candidate driver and vehicle pairs.
4. Engine returns eligible candidates and exclusion reasons.
5. Dispatcher selects a candidate or invokes an approved assignment policy.
6. Backend reserves the job and issues a time-limited offer.
7. Driver receives push/in-app notification.
8. Driver accepts or rejects before expiry.
9. On acceptance, assignment becomes active and shipment/job timeline is updated.
10. On rejection/expiry, reservation is released and job returns to dispatch queue.

**Acceptance Criteria:** Concurrent requests cannot create duplicate active assignments. Candidate ranking MUST never override hard eligibility constraints. Every decision records the rule-set version and exclusion/selection reason.

## 6.6 Journey J-006 — Pickup, Transport, and Delivery

1. Driver opens accepted assignment.
2. Driver completes required vehicle inspection.
3. Driver navigates to pickup and records arrival.
4. Driver verifies cargo count and condition.
5. Driver records discrepancies and evidence when applicable.
6. Driver confirms pickup; backend updates shipment and job state.
7. Driver starts trip; location events are collected only under authorized tracking conditions.
8. Driver reaches destination and starts delivery verification.
9. Driver completes the configured POD method.
10. Backend validates status, actor, required evidence, and duplicate submission.
11. Shipment/job are marked delivered/completed only after validation.
12. Customer and provider are notified.

**Acceptance Criteria:** Pickup and POD are idempotent; offline operations remain pending until server acknowledgement; location tracking respects permission and configured purpose/time scope.

## 6.7 Journey J-007 — Failed Delivery and Return

1. Driver selects a failure reason.
2. Driver adds notes and evidence.
3. Backend records DELIVERY_FAILED or a delivery attempt failure.
4. Dispatcher receives an operational task.
5. Dispatcher chooses retry, reschedule, alternate recipient, reassignment, return, or cancellation where allowed.
6. System creates a new attempt/job or return workflow.
7. Customer receives an appropriate notification.

**Acceptance Criteria:** Failed delivery cannot be converted directly into successful delivery without a valid subsequent completion event. All retries and return movements remain traceable.

## 6.8 Journey J-008 — Driver Offline Synchronization

1. Driver downloads assigned job data and permitted documents while connected.
2. The app stores supported operational data in encrypted local storage.
3. Driver performs an eligible action while offline.
4. The app writes an immutable local operation to an outbox with a client operation ID.
5. UI shows PENDING_SYNC, not server-confirmed completion.
6. On connectivity restoration, the sync worker submits queued operations in dependency order.
7. Server validates authorization, job state, timestamps, idempotency, and evidence.
8. Server accepts, rejects, or marks a conflict requiring review.
9. App updates local state only after server acknowledgement.

**Conflict Policy:** Server state is authoritative for assignment ownership and irreversible transitions. Client timestamps are retained as evidence but are not trusted as the sole authority for ordering or eligibility.

**Acceptance Criteria:** Replaying a queued operation does not duplicate the domain action. Conflicts are visible and recoverable. Evidence files are uploaded with checksum and completion verification.

## 6.9 Journey J-009 — Dispute and Refund Review

1. Customer opens a dispute against an order, shipment, delivery, or payment.
2. Customer selects reason and submits evidence.
3. Platform creates a case and freezes only the actions that policy requires.
4. Provider/driver receives a scoped response task.
5. Authorized reviewer evaluates evidence and communication history.
6. Reviewer records decision and rationale.
7. If refund/adjustment is required, finance workflow creates an authorized adjustment/refund request.
8. Provider adapter result updates payment/refund state.
9. Parties receive outcome notification.

**Acceptance Criteria:** Dispute resolution is auditable; financial actions require specific permission; a case decision does not directly mutate posted ledger entries.

---

# 7. Authorization and Permission Matrix

## 7.1 Authorization Model

DDI MUST implement RBAC with resource and attribute checks (ABAC) for organization, branch, assignment, owner, and participant scoping.

Permission evaluation order:

1. Authenticate actor.
2. Resolve active workspace and organization context.
3. Verify account and membership status.
4. Resolve role permissions.
5. Enforce organization/branch/team scope.
6. Enforce resource ownership or participant relationship.
7. Enforce state-transition and business policy.
8. Record audit event for sensitive actions.

Deny-by-default applies when no explicit grant is found.

## 7.2 Permission Naming Convention

`<domain>.<resource>.<action>`

Examples:

- `organization.profile.read`
- `organization.members.invite`
- `service.publish`
- `shipment.read`
- `shipment.hold`
- `dispatch.assignment.create`
- `driver.document.verify`
- `vehicle.maintenance.update`
- `finance.settlement.approve`
- `dispute.resolve`

## 7.3 Role Matrix

Legend: **F** = full within assigned scope; **M** = manage; **R** = read; **A** = approve; **S** = scoped/self only; **—** = no default access. Explicit grants may narrow or extend a template, subject to policy.

| Domain / Action | Owner | Org Admin | Ops Manager | Dispatcher | Fleet Manager | Driver Manager | Finance | Support | Driver | Customer |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| Organization settings | F | M | R | — | — | — | R | — | — | S |
| Members and roles | F | M | R | — | — | — | — | — | — | — |
| Service catalog | F | M | M | R | — | — | R | — | — | R published |
| Cargo requests | F | M | M | R | — | — | R | S | S assigned | F own |
| Orders | F | M | M | M | R | R | R financial | S | S linked | F own |
| Shipments | F | M | M | M | R | R | R financial | S | S assigned | F own |
| Dispatch assignments | F | M | M | M | R | R | — | — | S accept/execute | — |
| Driver records | F | M | M | R | R | M | — | S | S own | — |
| Vehicle records | F | M | M | R | M | R | — | — | S assigned | — |
| Documents | F | M | M | M scoped | M fleet | M drivers | R financial | S case | S own/job | S own/order |
| Pricing rules | F | M | M | R | — | — | R | — | — | — |
| Invoices/payments | F | M | R | — | — | — | M | S | S earnings | S own |
| Settlements/payouts | F | R | R | — | — | — | M/A | — | S own | — |
| Analytics | F | M | R | R dispatch | R fleet | R driver | R finance | — | S own | S own |
| Disputes | F | M | M | S assigned | — | — | M financial | M case | S respond | F own |
| Platform policy | — | — | — | — | — | — | — | — | — | — |

Platform Administrator and Platform Verifier permissions are separate from organization roles and MUST be granted through privileged internal identities.

## 7.4 Mandatory Authorization Rules

- A driver can read only jobs currently offered to them, assigned to them, or explicitly retained in their authorized history.
- A customer can read only orders, shipments, payments, and cases associated with their user or business organization.
- A provider can read only requests and shipments addressed to that provider or shared through a valid marketplace/booking relationship.
- Branch scope applies to lists, detail endpoints, exports, analytics, search, and background jobs.
- Finance permissions do not automatically grant operational dispatch permissions.
- Support access to sensitive records must be case-linked, time-bounded where practical, and audited.
- Platform administration must not use organization-scoped credentials.
- Privileged operations SHOULD require MFA or step-up authentication.

---

# 8. Logical Data Model and ERD

## 8.1 Data Modeling Principles

- PostgreSQL is the proposed transactional system of record.
- UUID identifiers are recommended for externally exposed entities.
- Monetary values use `NUMERIC(20, 4)` or a documented currency-specific precision strategy; binary floating point MUST NOT be used for money.
- All event and audit timestamps are stored in UTC using `TIMESTAMPTZ`.
- Country, currency, and language codes use ISO-compatible codes where applicable.
- Tenant ownership is explicit and queryable.
- Status fields are constrained by domain transition logic.
- Physical deletions are restricted for financial, audit, and operational evidence records.
- Large files are stored in object storage; relational tables retain metadata and secure object references.

## 8.2 Core Entities and Relationships

### Identity and Tenancy

| Entity | Key Fields | Relationships / Constraints |
|---|---|---|
| `users` | id, email, phone, status, created_at | Canonical person/account identity; unique normalized identifiers where verified |
| `user_profiles` | user_id, display_name, locale, timezone | 1:1 with users |
| `auth_identities` | id, user_id, provider, subject | Many identities may map to one user; provider+subject unique |
| `sessions` | id, user_id, expires_at, revoked_at | Many sessions per user |
| `organizations` | id, tenant_id, type, legal_name, display_name, status, country_code | Root business entity; unique tenant relationship |
| `branches` | id, organization_id, parent_branch_id, name, status | Organization hierarchy; parent must belong to same organization |
| `operational_locations` | id, organization_id, branch_id, address_id, geo_point | Owned by organization; branch optional |
| `organization_memberships` | id, organization_id, user_id, status, joined_at | Unique active membership per organization/user |
| `roles` | id, organization_id nullable, key, name, is_system | System or organization-defined role |
| `permissions` | id, key, description | Unique permission key |
| `role_permissions` | role_id, permission_id | Many-to-many |
| `membership_roles` | membership_id, role_id, scope_type, scope_id | Role assignment with optional branch/team scope |
| `invitations` | id, organization_id, email, role_id, token_hash, expires_at, status | Token stored hashed; one-time acceptance |

### Provider and Marketplace

| Entity | Key Fields | Relationships / Constraints |
|---|---|---|
| `provider_profiles` | id, organization_id nullable, user_id nullable, provider_type, verification_status | Exactly one primary owner context according to provider type |
| `services` | id, provider_profile_id, category_id, status, name, quote_mode | Provider-owned service |
| `service_coverage_areas` | id, service_id, country_code, area_geometry, origin/destination rules | Spatial coverage; versioned when changed |
| `service_schedules` | id, service_id, weekday, start_time, end_time, timezone | Multiple schedule windows per service |
| `service_cargo_rules` | id, service_id, cargo_category_id, eligibility, rule_version | Defines accepted/conditional/rejected cargo classes |
| `service_vehicle_requirements` | id, service_id, vehicle_type_id, requirement_json | Structured minimum capability requirements |
| `provider_verification_cases` | id, provider_profile_id, status, reviewer_id, decision_reason | Auditable review lifecycle |

### Customer, Cargo, Orders, and Quotations

| Entity | Key Fields | Relationships / Constraints |
|---|---|---|
| `customer_profiles` | id, user_id nullable, organization_id nullable, customer_type | Individual or business customer context |
| `addresses` | id, owner_user_id nullable, organization_id nullable, country_code, formatted_address, geo_point | Reusable address; access controlled by owner |
| `contacts` | id, owner context, name, phone, email, contact_type | Protected contact data |
| `cargo_profiles` | id, owner_context, category_id, description, declared_value, currency_code | User-supplied cargo description |
| `cargo_items` | id, cargo_profile_id, quantity, weight, length, width, height, packaging | One or more physical items |
| `cargo_requirements` | id, cargo_profile_id, requirement_type, value_json | Typed handling/temperature/equipment requirements |
| `cargo_documents` | id, cargo_profile_id, document_id, document_type | Links documents to cargo |
| `cargo_eligibility_assessments` | id, cargo_profile_id, service_id, vehicle_id nullable, result, rule_version, reasons_json | Stores decision and applied rule version |
| `orders` | id, customer_profile_id, provider_profile_id nullable, order_type, status, currency_code | Commercial/service request aggregate |
| `order_items` | id, order_id, item_type, reference_id nullable, description, quantity | Supports logistics request items and optional commerce references |
| `quotes` | id, order_id, provider_profile_id, version, status, valid_until, currency_code, total_amount | Immutable quote snapshot by version |
| `quote_lines` | id, quote_id, code, description, quantity, unit_amount, tax_amount, line_total | Line-level pricing snapshot |
| `bookings` | id, order_id, quote_id, status, confirmed_at | Confirmed service commitment |

### Shipment and Execution

| Entity | Key Fields | Relationships / Constraints |
|---|---|---|
| `shipments` | id, tenant_id, order_id, provider_profile_id, status, origin_address_id, destination_address_id | Logistics execution aggregate |
| `shipment_items` | id, shipment_id, cargo_item_id, quantity | Maps physical cargo into a shipment |
| `shipment_legs` | id, shipment_id, sequence_no, origin, destination, status | Multi-leg shipment support |
| `delivery_jobs` | id, shipment_id, shipment_leg_id nullable, job_type, status, scheduled_window | Operational task; distinct from shipment |
| `assignments` | id, delivery_job_id, driver_id, vehicle_id, status, reservation_expires_at | Concurrency-safe resource allocation |
| `trips` | id, provider_profile_id, driver_id, vehicle_id, status, started_at, ended_at | One trip may include multiple stops/jobs |
| `trip_stops` | id, trip_id, sequence_no, stop_type, address_id, status, planned_at, arrived_at | Ordered route stops |
| `tracking_events` | id, shipment_id, driver_id nullable, event_type, geo_point, recorded_at, received_at | Location/milestone history with privacy restrictions |
| `delivery_attempts` | id, delivery_job_id, attempt_no, outcome, reason_code, attempted_at | Explicit retries/failures |
| `proofs_of_delivery` | id, delivery_job_id, status, recipient_name, otp_verification_id nullable, submitted_at | POD metadata; evidence in linked documents |
| `incidents` | id, shipment_id, delivery_job_id nullable, reporter_id, category, severity, status | Operational exception and resolution history |
| `returns` | id, shipment_id, reason_code, status, created_at | Return workflow |

### Fleet and Driver

| Entity | Key Fields | Relationships / Constraints |
|---|---|---|
| `driver_profiles` | id, user_id, status, verification_status | One driver profile per user unless explicitly approved otherwise |
| `driver_qualifications` | id, driver_id, qualification_type, code, valid_from, valid_until | Supports license categories and certifications |
| `driver_documents` | id, driver_id, document_id, document_type, status | Verified document relationship |
| `driver_availability` | id, driver_id, status, starts_at, ends_at, zone_id nullable | Availability intervals; conflict validation |
| `vehicle_types` | id, code, name, category | Configurable vehicle taxonomy |
| `vehicles` | id, organization_id nullable, owner_provider_id, vehicle_type_id, registration, status | Vehicle ownership and operating status |
| `vehicle_capabilities` | id, vehicle_id, capability_key, numeric_value, text_value, metadata_json | Payload, volume, refrigeration, equipment, dimensions |
| `vehicle_documents` | id, vehicle_id, document_id, document_type, valid_until | Registration, insurance, inspection |
| `vehicle_inspections` | id, vehicle_id, driver_id, status, checklist_json, submitted_at | Pre-trip and periodic inspection |
| `vehicle_maintenance_records` | id, vehicle_id, maintenance_type, status, due_at, completed_at | Maintenance history |
| `driver_vehicle_links` | id, driver_id, vehicle_id, valid_from, valid_until | Time-bounded relationship |

### Finance, Documents, Communication, and Governance

| Entity | Key Fields | Relationships / Constraints |
|---|---|---|
| `payment_intents` | id, order_id, provider_key, provider_reference, status, amount, currency_code | External payment request state |
| `payment_transactions` | id, payment_intent_id, transaction_type, provider_reference, status, amount | Provider-authoritative transaction details |
| `ledger_accounts` | id, tenant_id, account_code, currency_code, account_type | Financial account per tenant/currency |
| `ledger_entries` | id, transaction_group_id, account_id, debit, credit, currency_code, posted_at | Immutable balanced entries |
| `invoices` | id, order_id, invoice_number, status, total_amount, currency_code | Invoice document/record |
| `settlements` | id, provider_profile_id, status, period_start, period_end, total_amount | Payout/settlement batch |
| `payouts` | id, settlement_id, recipient_type, recipient_id, status, amount | Provider/driver payout record |
| `documents` | id, owner_context, storage_key, mime_type, checksum, status, version | Metadata only; object storage holds content |
| `document_reviews` | id, document_id, reviewer_id, decision, reason, reviewed_at | Append-only review history |
| `conversations` | id, context_type, context_id, status | Context-linked conversation |
| `messages` | id, conversation_id, sender_id, body, sent_at | Participant authorization required |
| `notifications` | id, user_id, category, resource_type, resource_id, read_at | User-targeted notification |
| `support_tickets` | id, requester_id, category, status, priority | Support case |
| `disputes` | id, order_id nullable, shipment_id nullable, payment_id nullable, status, reason_code | Must reference at least one supported subject |
| `reviews` | id, reviewer_id, reviewee_type, reviewee_id, order_id, rating | One eligible review per policy-defined transaction |
| `audit_logs` | id, actor_id, tenant_id nullable, action, resource_type, resource_id, occurred_at, metadata | Append-only security/business audit |
| `outbox_events` | id, aggregate_type, aggregate_id, event_type, payload, occurred_at, published_at | Transactional outbox |
| `idempotency_records` | id, actor_id, key, request_hash, response_reference, expires_at | Unique actor+key+operation scope |

## 8.3 Relationship Summary

```mermaid
erDiagram
    USERS ||--o{ ORGANIZATION_MEMBERSHIPS : joins
    ORGANIZATIONS ||--o{ ORGANIZATION_MEMBERSHIPS : contains
    ORGANIZATIONS ||--o{ BRANCHES : has
    ORGANIZATIONS ||--o{ PROVIDER_PROFILES : owns
    PROVIDER_PROFILES ||--o{ SERVICES : publishes
    SERVICES ||--o{ SERVICE_CARGO_RULES : defines
    CUSTOMER_PROFILES ||--o{ ORDERS : creates
    ORDERS ||--o{ QUOTES : receives
    QUOTES ||--o| BOOKINGS : accepted_as
    ORDERS ||--o{ SHIPMENTS : produces
    SHIPMENTS ||--o{ SHIPMENT_ITEMS : contains
    SHIPMENTS ||--o{ SHIPMENT_LEGS : comprises
    SHIPMENT_LEGS ||--o{ DELIVERY_JOBS : generates
    DELIVERY_JOBS ||--o{ ASSIGNMENTS : assigned_through
    DRIVER_PROFILES ||--o{ ASSIGNMENTS : receives
    VEHICLES ||--o{ ASSIGNMENTS : allocated_to
    SHIPMENTS ||--o{ TRACKING_EVENTS : records
    DELIVERY_JOBS ||--o{ PROOFS_OF_DELIVERY : evidenced_by
    ORDERS ||--o{ PAYMENT_INTENTS : payable_through
    PAYMENT_INTENTS ||--o{ PAYMENT_TRANSACTIONS : records
    ORGANIZATIONS ||--o{ LEDGER_ACCOUNTS : owns
    LEDGER_ACCOUNTS ||--o{ LEDGER_ENTRIES : posts
```

## 8.4 Database Constraints and Indexes

- Unique normalized email/phone constraints apply only according to verification and account policy.
- `organization_memberships` MUST prevent duplicate active membership for the same user/organization.
- `assignments` MUST enforce one active/reserved assignment per delivery job through transactional locking and an appropriate partial unique constraint where feasible.
- `quotes` MUST have a unique `(order_id, provider_profile_id, version)` constraint.
- `idempotency_records` MUST enforce unique `(actor_id, key, operation_scope)`.
- Geospatial queries MUST use PostGIS indexes where applicable.
- Common indexes include tenant_id, organization_id, status, created_at, scheduled windows, and foreign keys used by list screens.
- Financial entry tables MUST be append-only at the application and database permission layers.
- All high-volume event/history tables MUST have a retention and partitioning strategy before scale thresholds are reached.

---

# 9. API Contract Specification

## 9.1 General API Rules

- Base path: `/api/v1`.
- Transport: HTTPS only in production.
- Format: JSON using UTF-8.
- Authentication: OIDC-compatible bearer access token.
- Authorization: server-side RBAC/ABAC and tenant/resource checks.
- Pagination: cursor-based for high-volume collections.
- Sorting: explicit allowlisted fields only.
- Filtering: typed and allowlisted query parameters.
- Mutating operations: idempotency key required for booking, payment, assignment, pickup confirmation, POD submission, and other non-repeatable commands.
- Dates: ISO 8601 UTC in API payloads.
- Monetary values: decimal strings, never JSON floating-point values.
- API errors: stable machine-readable code plus safe human-readable message.
- Correlation: every response includes or exposes a request/correlation identifier.

## 9.2 Standard Request Headers

```http
Authorization: Bearer <access_token>
Content-Type: application/json
Accept: application/json
X-Workspace-Type: services|driver|customer|platform
X-Organization-Id: <uuid>        # required for organization-scoped operations
Idempotency-Key: <opaque-key>    # required for designated commands
X-Correlation-Id: <uuid>         # optional client-supplied trace correlation
```

The server MUST derive user identity from the validated token, not from a client-supplied user ID. Workspace and organization headers are context hints and MUST be validated against membership and authorization.

## 9.3 Standard Response Envelope

Successful resource response:

```json
{
  "data": {
    "id": "7f86c7e3-a35e-49d4-8dc1-6df46b4f2a11",
    "status": "CONFIRMED"
  },
  "meta": {
    "request_id": "3dd9f2fc-7a0a-4a5f-b9cf-99a1133ec290"
  }
}
```

Collection response:

```json
{
  "data": [],
  "meta": {
    "next_cursor": null,
    "has_more": false,
    "request_id": "3dd9f2fc-7a0a-4a5f-b9cf-99a1133ec290"
  }
}
```

Error response:

```json
{
  "error": {
    "code": "SHIPMENT_STATE_CONFLICT",
    "message": "The shipment cannot be changed from its current state.",
    "details": {
      "current_state": "IN_TRANSIT",
      "requested_action": "CANCEL"
    }
  },
  "meta": {
    "request_id": "3dd9f2fc-7a0a-4a5f-b9cf-99a1133ec290"
  }
}
```

## 9.4 Standard HTTP Status Mapping

| Status | Meaning |
|---|---|
| 200 | Successful read or command with representation |
| 201 | Resource created |
| 202 | Accepted for asynchronous processing |
| 204 | Successful operation with no response body |
| 400 | Malformed request or invalid parameter syntax |
| 401 | Missing or invalid authentication |
| 403 | Authenticated but not authorized |
| 404 | Resource not found or not visible to actor |
| 409 | State conflict, duplicate resource, or idempotency conflict |
| 422 | Valid syntax but domain validation failed |
| 429 | Rate limit exceeded |
| 500 | Unexpected internal error |
| 502/503/504 | External dependency or service availability issue |

The API SHOULD avoid distinguishing hidden cross-tenant resources from nonexistent resources where doing so would leak resource existence.

## 9.5 API Domain Map

| Domain | Base Path | Main Responsibilities |
|---|---|---|
| Identity | `/auth`, `/users`, `/sessions` | User profile, sessions, devices |
| Tenancy | `/organizations`, `/branches`, `/memberships` | Organization and access administration |
| Workspace | `/workspaces` | Context and capability discovery |
| Provider | `/providers`, `/services` | Provider profile and service catalog |
| Cargo | `/cargo` | Cargo profiles, items, requirements, eligibility |
| Customer | `/customers`, `/addresses` | Customer profiles and saved addresses |
| Orders | `/orders`, `/quotes`, `/bookings` | Requests, quotes, bookings |
| Logistics | `/shipments`, `/shipment-legs` | Shipment lifecycle |
| Dispatch | `/delivery-jobs`, `/assignments`, `/dispatch` | Job creation and assignment |
| Driver | `/drivers`, `/availability` | Driver profile and schedule |
| Fleet | `/vehicles`, `/inspections`, `/maintenance` | Fleet records and eligibility |
| Routing | `/routes`, `/trips`, `/stops` | Route and trip management |
| Tracking | `/tracking` | Location and milestone events |
| POD | `/proof-of-delivery` | Delivery evidence |
| Pricing | `/pricing`, `/quotes` | Rate rules and price calculations |
| Finance | `/payments`, `/invoices`, `/ledger`, `/settlements` | Payment and settlement records |
| Documents | `/documents`, `/verification` | Document lifecycle |
| Communications | `/conversations`, `/messages`, `/notifications` | Messaging and alerts |
| Governance | `/disputes`, `/support`, `/audit` | Cases and audit visibility |
| Integrations | `/integrations`, `/webhooks` | External adapters and subscriptions |

## 9.6 Core Endpoint Contracts

### Identity and Workspace

| Method | Endpoint | Purpose | Authorization |
|---|---|---|---|
| GET | `/api/v1/me` | Current user and permitted contexts | Authenticated |
| GET | `/api/v1/workspaces` | List available workspaces | Authenticated |
| POST | `/api/v1/workspaces/resolve` | Validate requested workspace context | Authenticated |
| GET | `/api/v1/organizations` | List memberships | Authenticated |
| POST | `/api/v1/organizations` | Create organization | `organization.create` |
| POST | `/api/v1/organizations/{id}/invitations` | Invite member | `organization.members.invite` |
| PATCH | `/api/v1/organizations/{id}/members/{memberId}` | Change member status/role | `organization.members.manage` |

### Services and Provider

| Method | Endpoint | Purpose | Authorization |
|---|---|---|---|
| GET | `/api/v1/providers/{id}` | Read public/provider-scoped profile | Public or authorized |
| POST | `/api/v1/services` | Create service draft | `service.create` |
| GET | `/api/v1/services` | Search published services | Public with policy filtering |
| GET | `/api/v1/services/{id}` | Read service detail | Public/authorized |
| PATCH | `/api/v1/services/{id}` | Update service draft | `service.update` |
| POST | `/api/v1/services/{id}/publish` | Publish service | `service.publish` |
| POST | `/api/v1/services/{id}/pause` | Pause service | `service.pause` |

### Cargo and Orders

| Method | Endpoint | Purpose | Authorization |
|---|---|---|---|
| POST | `/api/v1/cargo` | Create cargo request/profile | Customer owner |
| GET | `/api/v1/cargo/{id}` | Read cargo profile | Owner/authorized participant |
| POST | `/api/v1/cargo/{id}/validate` | Run cargo validation | Owner/provider with scope |
| POST | `/api/v1/orders` | Submit service request/order | Customer owner |
| GET | `/api/v1/orders` | List visible orders | Scoped participant |
| GET | `/api/v1/orders/{id}` | Read order | Scoped participant |
| POST | `/api/v1/orders/{id}/quotes` | Issue quote | Provider authorized |
| POST | `/api/v1/quotes/{id}/accept` | Accept quote and request booking | Customer owner; idempotent |
| POST | `/api/v1/bookings/{id}/cancel` | Request cancellation | Authorized party; policy checked |

### Shipment and Dispatch

| Method | Endpoint | Purpose | Authorization |
|---|---|---|---|
| GET | `/api/v1/shipments` | List visible shipments | Scoped participant |
| GET | `/api/v1/shipments/{id}` | Shipment detail | Scoped participant |
| POST | `/api/v1/shipments/{id}/hold` | Place shipment on hold | `shipment.hold` |
| POST | `/api/v1/shipments/{id}/delivery-jobs` | Create operational job | `dispatch.job.create` |
| GET | `/api/v1/delivery-jobs/unassigned` | List unassigned jobs | `dispatch.job.read` |
| POST | `/api/v1/delivery-jobs/{id}/evaluate` | Evaluate eligible driver/vehicle candidates | `dispatch.evaluate` |
| POST | `/api/v1/delivery-jobs/{id}/assignments` | Create assignment offer | `dispatch.assignment.create` |
| POST | `/api/v1/assignments/{id}/accept` | Driver accepts offer | Assigned driver |
| POST | `/api/v1/assignments/{id}/reject` | Driver rejects offer | Assigned driver |
| POST | `/api/v1/assignments/{id}/release` | Release/reassign job | Dispatcher or policy |

### Driver Execution

| Method | Endpoint | Purpose | Authorization |
|---|---|---|---|
| GET | `/api/v1/drivers/me/assignments` | Driver's assignments | Self |
| PATCH | `/api/v1/drivers/me/availability` | Update availability | Self |
| POST | `/api/v1/delivery-jobs/{id}/arrival` | Record arrival | Assigned driver |
| POST | `/api/v1/delivery-jobs/{id}/pickup-confirmation` | Confirm pickup | Assigned driver; idempotent |
| POST | `/api/v1/trips/{id}/start` | Start trip | Assigned driver |
| POST | `/api/v1/tracking/events` | Submit tracking event batch | Authorized driver/device |
| POST | `/api/v1/delivery-jobs/{id}/proof-of-delivery` | Submit POD | Assigned driver; idempotent |
| POST | `/api/v1/delivery-jobs/{id}/delivery-failure` | Record failed delivery | Assigned driver |
| POST | `/api/v1/incidents` | Submit operational incident | Authenticated scoped actor |
| POST | `/api/v1/sync/operations` | Submit offline operation batch | Registered driver device |

### Finance and Documents

| Method | Endpoint | Purpose | Authorization |
|---|---|---|---|
| POST | `/api/v1/payment-intents` | Create payment intent | Customer/finance workflow |
| GET | `/api/v1/payments/{id}` | Read payment status | Authorized participant |
| POST | `/api/v1/payments/{id}/refund-requests` | Request refund | `finance.refund.request` |
| GET | `/api/v1/invoices` | List invoices | Finance/customer scope |
| GET | `/api/v1/settlements` | List settlements | Finance role |
| POST | `/api/v1/documents/upload-sessions` | Create secure upload session | Document owner/authorized actor |
| POST | `/api/v1/documents/{id}/submit-review` | Submit document for review | Document owner |
| GET | `/api/v1/documents/{id}/download` | Create short-lived download URL | Document access policy |

## 9.7 Representative Request Schemas

### Create Cargo Request

```json
{
  "category_code": "FURNITURE",
  "description": "Household furniture shipment",
  "items": [
    {
      "description": "Dining table",
      "quantity": 1,
      "weight_kg": "42.500",
      "dimensions_cm": { "length": "180", "width": "95", "height": "78" },
      "packaging_code": "PROTECTED_WRAP"
    }
  ],
  "requirements": [
    { "type": "FRAGILE", "value": true },
    { "type": "LOADING_ASSISTANCE", "value": true }
  ],
  "pickup": {
    "address_id": "fca7c8b7-70ba-4b1a-b08f-bdfd6c610b8a",
    "contact_id": "5c27931f-2d7c-430b-bd27-0e6ed62e6c0c"
  },
  "destination": {
    "address_id": "9de6f578-4aa5-42f0-bef1-539f8bb0dd0a",
    "contact_id": "b41b240c-8e5f-4de6-a648-7353b9f6ff1b"
  },
  "schedule": {
    "pickup_from": "2026-12-22T08:00:00Z",
    "pickup_until": "2026-12-22T12:00:00Z",
    "delivery_deadline": "2026-12-23T18:00:00Z"
  },
  "currency_code": "DZD"
}
```

### Issue Quote

```json
{
  "currency_code": "DZD",
  "valid_until": "2026-12-21T18:00:00Z",
  "lines": [
    { "code": "BASE_FARE", "description": "Base transport fee", "quantity": "1", "unit_amount": "1800.00" },
    { "code": "DISTANCE", "description": "Distance charge", "quantity": "1", "unit_amount": "950.00" },
    { "code": "HANDLING", "description": "Loading assistance", "quantity": "1", "unit_amount": "500.00" }
  ],
  "tax_lines": [],
  "assumptions": ["Cargo dimensions are as declared by the customer."],
  "exclusions": ["Additional waiting time is not included."]
}
```

### Create Assignment Offer

```json
{
  "driver_id": "41af2205-6af0-4295-9d44-2d95b3a891a1",
  "vehicle_id": "cb863c15-e8bf-4806-8ec6-6a6e1c15223b",
  "offer_expires_at": "2026-12-20T14:05:00Z",
  "scheduled_start_at": "2026-12-22T08:00:00Z",
  "dispatch_mode": "MANUAL",
  "decision_reason": "Eligible driver and vehicle selected by dispatcher"
}
```

### Submit Proof of Delivery

```json
{
  "outcome": "DELIVERED",
  "recipient_name": "Authorized Recipient",
  "verification_method": "OTP",
  "otp_challenge_id": "d41e2d49-1b0e-496d-8a8e-0ad57d9a5e5a",
  "condition_code": "RECEIVED_IN_GOOD_CONDITION",
  "notes": "Package handed to the named recipient.",
  "evidence_document_ids": ["1bd88bf7-2bb1-4326-984b-52dc2f78eec3"],
  "client_recorded_at": "2026-12-22T15:42:00Z"
}
```

The sample payloads are illustrative contract examples. Exact field validation and schema definitions MUST be published in OpenAPI before implementation.

## 9.8 API Concurrency, Idempotency, and Transactions

- Booking, payment intent, assignment, pickup, POD, and refund commands MUST accept an idempotency key.
- The server MUST bind an idempotency record to actor, operation scope, and request hash.
- Reuse of a key with a different request body MUST return a conflict.
- Assignment reservation MUST lock or conditionally update the delivery job within a transaction.
- State transitions MUST use compare-and-set or equivalent optimistic concurrency checks.
- The API SHOULD expose a resource version or `ETag` for mutable resources where client concurrency is relevant.
- Outbound events MUST be written to a transactional outbox in the same transaction as the domain state change.

## 9.9 OpenAPI Deliverables

The implementation repository MUST contain versioned OpenAPI documents organized by domain or a generated aggregate specification. CI MUST validate schemas, examples, operation IDs, security definitions, and backward compatibility rules.

---

# 10. Domain Events and AsyncAPI Contracts

## 10.1 Event Design Rules

Every event MUST include:

- `event_id`: globally unique ID.
- `event_type`: stable domain event name.
- `event_version`: schema version.
- `occurred_at`: UTC timestamp.
- `producer`: module/service identifier.
- `tenant_id`: tenant context where applicable.
- `organization_id`: organization context where applicable.
- `aggregate_type` and `aggregate_id`.
- `correlation_id` and optional `causation_id`.
- `actor`: actor type and identifier, subject to privacy minimization.
- `data`: versioned event payload.

Events represent facts that have already occurred. Commands represent requested actions and MUST NOT be published as if they were completed facts.

## 10.2 Standard Event Envelope

```json
{
  "event_id": "9f2cc194-7d1e-4481-a0f1-78a9b6b42c14",
  "event_type": "shipment.assigned",
  "event_version": 1,
  "occurred_at": "2026-12-20T13:55:00Z",
  "producer": "dispatch",
  "tenant_id": "0c9e4a2a-4b84-41d0-9857-dfdc8c7d04c3",
  "organization_id": "e6a78b7d-2fd5-4d79-a50c-623c8ca8ccf9",
  "aggregate_type": "shipment",
  "aggregate_id": "56405d73-42b4-4c7e-bf11-7ea0b874d7d0",
  "correlation_id": "4ec8f40b-77c3-45af-a1b0-5d4f64c4f0e5",
  "causation_id": "f275e2ae-7028-4208-b8a3-51b7e4a5a0e1",
  "actor": { "type": "USER", "id": "c7d8a7fe-20a0-4d10-b3b6-33c92a16e04a" },
  "data": {
    "delivery_job_id": "cc2fb733-b19e-4756-8b90-d220ef30a412",
    "assignment_id": "6bf24f85-e4ee-4a48-9eb7-a53ed55cae7e",
    "driver_id": "41af2205-6af0-4295-9d44-2d95b3a891a1",
    "vehicle_id": "cb863c15-e8bf-4806-8ec6-6a6e1c15223b"
  }
}
```

## 10.3 Initial Event Catalog

| Event | Producer | Trigger | Consumers |
|---|---|---|---|
| `organization.created` | Tenancy | Organization created | Verification, notifications, analytics |
| `organization.verification_submitted` | Verification | Case submitted | Platform review queue |
| `organization.verified` | Governance | Verification approved | Provider, service, notification |
| `service.published` | Marketplace | Service published | Search index, notification, analytics |
| `service.paused` | Marketplace | Service paused | Search index, booking validation |
| `cargo.created` | Cargo | Cargo profile created | Order workflow, audit |
| `cargo.validated` | Cargo | Eligibility assessment completed | Order, quote, dispatch |
| `quote.issued` | Pricing/Orders | Quote issued | Customer notification, analytics |
| `quote.accepted` | Orders | Quote accepted | Booking, shipment creation |
| `booking.confirmed` | Orders | Booking confirmed | Shipment, payment, notification |
| `shipment.created` | Logistics | Shipment created | Dispatch, tracking, analytics |
| `delivery_job.created` | Dispatch | Job generated | Dispatch queue |
| `assignment.offered` | Dispatch | Offer created | Driver notifications |
| `assignment.accepted` | Dispatch | Driver accepts | Shipment timeline, task queue |
| `assignment.expired` | Dispatch | Offer expires | Dispatch queue |
| `shipment.picked_up` | Logistics | Pickup confirmed | Customer updates, tracking, billing rules |
| `trip.started` | Routing | Trip starts | Tracking, operations dashboard |
| `tracking.location_received` | Tracking | Valid location batch accepted | Tracking projection, ETA service |
| `shipment.delayed` | Logistics | Delay threshold/policy met | Dispatcher, customer notification |
| `delivery_attempt.failed` | Delivery | Failure submitted | Dispatch, support, customer notification |
| `proof_of_delivery.submitted` | Delivery | POD submitted | POD validation |
| `shipment.delivered` | Logistics | POD accepted and completion rule met | Orders, finance, customer, analytics |
| `payment.authorized` | Payments | Provider authorization confirmed | Booking, finance |
| `payment.failed` | Payments | Provider reports failure | Customer, order workflow |
| `refund.completed` | Payments | Provider confirms refund | Ledger, customer, dispute |
| `settlement.completed` | Finance | Settlement finalized | Provider/driver notification, ledger |
| `dispute.opened` | Governance | Dispute created | Support, provider, finance |

## 10.4 Delivery Guarantees

- Event delivery is at least once; consumers MUST be idempotent.
- Ordering is guaranteed only within a defined aggregate/partition key, not globally.
- Consumers MUST store processed event IDs or an equivalent deduplication marker.
- Poison messages MUST be isolated and observable; they MUST NOT block unrelated aggregates indefinitely.
- Retry policy MUST use bounded exponential backoff and dead-letter handling.
- Schema changes MUST be backward compatible within the same event version. Breaking changes require a new version.
- Outbox publication lag and consumer lag MUST be monitored.

## 10.5 Event Privacy

Events MUST contain only information needed by authorized consumers. Full addresses, phone numbers, document contents, payment secrets, access tokens, OTP values, and raw identity documents MUST NOT be broadcast in general-purpose domain events.

---

# 11. Universal Cargo and Eligibility Engine

## 11.1 Cargo Taxonomy

The taxonomy supports parcels, documents, commercial goods, palletized goods, furniture, automotive parts, agricultural goods, industrial goods, heavy cargo, oversized cargo, refrigerated goods, perishables, bulk cargo, containerized cargo, specialized cargo, and regulated cargo.

Taxonomy configuration MUST be country-aware and versioned. The existence of a category does not imply that transport is permitted or available in every market.

## 11.2 Cargo Attribute Model

Attributes may include:

- Category and subcategory.
- Item count and package count.
- Weight and dimensions.
- Volume and stacking constraints.
- Packaging type.
- Declared value and currency.
- Fragility and orientation.
- Temperature range and monitoring requirements.
- Loading/unloading equipment.
- Liftgate, crane, pallet, or securing requirements.
- Regulatory class and supporting documents.
- Insurance declarations.

Values MUST use explicit units. The platform MUST normalize internal measurements while preserving user-entered values and units for audit/display.

## 11.3 Eligibility Evaluation

The engine evaluates:

1. Service category and published capabilities.
2. Cargo type and handling requirements.
3. Vehicle payload, volume, dimensions, and equipment.
4. Driver licenses, qualifications, and status.
5. Route restrictions and vehicle constraints.
6. Market-specific regulatory rules.
7. Required permits and insurance evidence.
8. Provider verification and service scope.

Result codes:

- `ELIGIBLE`
- `CONDITIONALLY_ELIGIBLE`
- `REQUIRES_REVIEW`
- `INELIGIBLE`

Every result MUST include rule-set version, evaluated resources, timestamp, and reason codes. `INELIGIBLE` results MUST NOT be overridden by ordinary dispatch ranking. Any authorized exception must be a separately governed approval workflow.

---

# 12. Realtime Tracking and Location Privacy

## 12.1 Tracking Model

The system distinguishes:

- Operational milestone events.
- Driver device location samples.
- Last-known location projection.
- ETA estimates.
- Route progress and stop arrival events.

A location sample MUST include device/driver identity, shipment/job context, recorded timestamp, received timestamp, coordinate accuracy where available, and source metadata. Retention and precision are policy-controlled.

## 12.2 Authorization

Location access is limited to users with a current operational relationship to the shipment or an approved platform support/governance case. Driver tracking MUST be transparent, purpose-limited, and active only within authorized operational windows or other explicitly consented functions.

## 12.3 Client Behavior

- Show last update time.
- Indicate stale or unavailable location.
- Avoid presenting interpolated positions as actual GPS samples.
- Queue permitted samples when offline and apply server-side validation on sync.
- Stop collection when the job/window ends or permission is withdrawn, subject to applicable law and safety policy.

---

# 13. Offline Synchronization Specification

## 13.1 Local Storage

The Android application SHOULD use an encrypted local database for cached assignment data, approved contact details, operational instructions, and pending operation records. Authentication secrets MUST use platform secure storage.

## 13.2 Operation Envelope

```json
{
  "client_operation_id": "6c1b5c06-1c8c-4f1a-8de7-983b0c4c5ad2",
  "operation_type": "PICKUP_CONFIRMATION",
  "aggregate_type": "delivery_job",
  "aggregate_id": "cc2fb733-b19e-4756-8b90-d220ef30a412",
  "client_recorded_at": "2026-12-22T10:15:00Z",
  "device_id": "b78446aa-9cbe-4f4b-b0f7-2ff07f25d9cb",
  "payload": {
    "package_count_received": 4,
    "condition_code": "NO_VISIBLE_DAMAGE",
    "evidence_document_ids": []
  }
}
```

## 13.3 Synchronization Rules

- Every local operation has a globally unique client operation ID.
- Operations are uploaded in dependency order.
- Server acknowledgement is required before displaying confirmed state.
- Replays return the original outcome when the operation ID and request hash match.
- Same operation ID with different payload is rejected as an idempotency conflict.
- Server state is authoritative for assignment ownership and irreversible transitions.
- Conflicts produce actionable client states; they must not silently overwrite server state.
- Evidence uploads use resumable or retry-safe transfers and checksum validation.
- Background sync MUST respect Android execution limits, network state, and battery constraints.

## 13.4 Conflict Categories

- `RESOURCE_NOT_FOUND`
- `ASSIGNMENT_NO_LONGER_ACTIVE`
- `STATE_TRANSITION_CONFLICT`
- `DOCUMENT_UPLOAD_INCOMPLETE`
- `DUPLICATE_OPERATION`
- `AUTHORIZATION_REVOKED`
- `POLICY_CHANGED`
- `REQUIRES_MANUAL_REVIEW`

---

# 14. Security, Privacy, and Compliance Requirements

## 14.1 Authentication

- OIDC-compatible identity integration.
- MFA for privileged internal and organization roles, with risk-based policies.
- Secure token storage in clients.
- Short-lived access tokens and refresh-token rotation/revocation according to identity provider capability.
- Session and device revocation.
- Rate limiting for login, recovery, OTP, and sensitive endpoints.

## 14.2 Authorization and Tenant Isolation

- Deny by default.
- Backend checks for every resource operation.
- Tenant/organization/branch scoping on list, detail, export, search, event consumer, and background worker paths.
- No reliance on frontend route guards as a security boundary.
- Automated cross-tenant access tests in CI.

## 14.3 Data Protection

- TLS in transit.
- Encryption at rest for databases, backups, and object storage.
- Secret manager for credentials and API keys.
- Signed, short-lived object download URLs.
- Data minimization in logs and events.
- Document malware scanning and file validation.
- Backup encryption and restore testing.
- Data retention and deletion policy by data class and jurisdiction.

## 14.4 Audit

Audit records MUST capture actor, action, target resource, tenant/organization context, timestamp, source channel, correlation ID, and safe change metadata. Secrets, OTP values, full payment credentials, and document contents MUST NOT be written to audit logs.

## 14.5 Compliance Governance

Country-specific transport, cargo, tax, employment, privacy, and payment requirements require documented review before market activation. The platform MUST support effective-dated policy versions. A generic cargo category is not legal permission to transport that cargo.

## 14.6 Security Verification

Security testing SHOULD map to OWASP ASVS and OWASP API Security Top 10. At minimum, test authentication bypass, broken object-level authorization, privilege escalation, tenant leakage, mass assignment, injection, SSRF in integrations, file upload abuse, rate-limit bypass, and sensitive data exposure.

---

# 15. Non-Functional Requirements and Service Objectives

The following values are provisional engineering targets. Product, architecture, and operations must validate them against launch scale and budget.

| ID | Requirement | Initial Target / Rule | Verification |
|---|---|---|---|
| NFR-001 | Availability | 99.9% monthly target for core SaaS APIs after production stabilization | Monthly SLI report |
| NFR-002 | API latency | p95 under 500 ms for common read/write APIs excluding external provider time | Load test and telemetry |
| NFR-003 | Error rate | Under 1% server-side 5xx for core APIs during normal load | Metrics |
| NFR-004 | Idempotency | No duplicate booking, assignment, pickup, or POD domain action under retry | Integration tests |
| NFR-005 | Tenant isolation | Zero unauthorized cross-tenant reads/writes in security test suite | Automated security tests |
| NFR-006 | Offline execution | Supported driver operations persist locally and synchronize after connectivity returns | Mobile offline tests |
| NFR-007 | Event processing | Outbox events are eventually published; processing lag is monitored | Queue telemetry |
| NFR-008 | Recovery | RPO/RTO values defined per deployment tier before production | Recovery exercise |
| NFR-009 | Localization | Locale-aware date, time, number, currency, and RTL behavior | Localization QA |
| NFR-010 | Accessibility | Keyboard and screen-reader support for critical web flows | Accessibility audit |
| NFR-011 | Data integrity | Posted finance and audit records are immutable | Database and API tests |
| NFR-012 | Observability | Structured logs, metrics, traces, correlation IDs | Operational readiness review |

## 15.1 Capacity Planning Inputs

Before public launch, define expected concurrent users, daily orders, peak dispatch operations per minute, location event rate, document upload volume, retention windows, and data growth. Infrastructure sizing must be derived from these inputs and load-test results rather than guessed capacity claims.

## 15.2 Recovery Objectives

RPO and RTO MUST be specified separately for shared SaaS, dedicated cloud, and self-hosted profiles. Backup existence alone is not sufficient; restoration must be tested and recorded.

---

# 16. Observability and Operations

## 16.1 Required Signals

- Structured application logs.
- Request latency and status metrics.
- Database connection, query latency, and lock metrics.
- Queue depth, retry, and dead-letter metrics.
- Outbox publication lag.
- Webhook delivery attempts and failures.
- External payment/map/SMS provider health.
- Android crash and sync failure rates.
- Dispatch offer acceptance and expiry rates.
- Shipment exception and failed delivery rates.
- Security and authorization denial events.

## 16.2 Correlation

A correlation ID MUST propagate across API requests, domain commands, outbox events, background jobs, provider adapters, and logs where technically possible.

## 16.3 Operational Alerts

Alerts SHOULD be created for sustained API error spikes, database saturation, event backlog, repeated payment-provider failures, webhook failure spikes, abnormal authorization patterns, offline sync backlog anomalies, and failed backup/restore jobs.

## 16.4 Runbooks

Production launch requires runbooks for:

- API outage.
- Database failover/recovery.
- Queue backlog and poison messages.
- Payment provider outage.
- Map/routing provider outage.
- Document storage outage.
- Suspected tenant data exposure.
- Credential rotation.
- Mobile release rollback.
- Backup restoration.

---

# 17. Proposed Technical Architecture

## 17.1 Logical Components

```mermaid
flowchart TB
    subgraph Clients
      WEBB[Services Owners Web]
      WEBC[Customer Web]
      ANDR[Driver Android]
      ADMIN[Platform Admin Web]
    end
    subgraph Edge
      CDN[CDN / WAF / Rate Limiting]
      API[API Gateway / Backend API]
    end
    subgraph Application
      IAM[Identity & Tenancy]
      MARKET[Provider & Service Catalog]
      CARGO[Cargo & Eligibility]
      ORD[Orders & Quotations]
      LOG[Shipment & Delivery]
      DIS[Dispatch]
      FLEET[Drivers & Fleet]
      FIN[Pricing & Finance]
      COMMS[Messaging & Notifications]
      GOV[Governance & Documents]
    end
    subgraph Data
      PG[(PostgreSQL + PostGIS)]
      REDIS[(Redis)]
      OBJ[(S3-Compatible Object Storage)]
      OUTBOX[Transactional Outbox]
      QUEUE[Job/Event Workers]
    end
    subgraph External
      MAPS[Maps / Routing]
      PAY[Payment Providers]
      MSG[Email / SMS / Push]
      ERP[ERP / WMS / Commerce APIs]
    end
    WEBB --> CDN
    WEBC --> CDN
    ANDR --> CDN
    ADMIN --> CDN
    CDN --> API
    API --> IAM
    API --> MARKET
    API --> CARGO
    API --> ORD
    API --> LOG
    API --> DIS
    API --> FLEET
    API --> FIN
    API --> COMMS
    API --> GOV
    IAM --> PG
    MARKET --> PG
    CARGO --> PG
    ORD --> PG
    LOG --> PG
    DIS --> PG
    FLEET --> PG
    FIN --> PG
    GOV --> OBJ
    API --> REDIS
    PG --> OUTBOX
    OUTBOX --> QUEUE
    QUEUE --> COMMS
    QUEUE --> MAPS
    QUEUE --> PAY
    QUEUE --> MSG
    QUEUE --> ERP
```

## 17.2 Module Boundaries

| Module | Owns | Must Not Own |
|---|---|---|
| Identity/Tenancy | Users, organizations, membership, roles | Shipment business state |
| Marketplace | Provider profiles, services, coverage | Payment ledger |
| Cargo | Cargo profiles, attributes, eligibility assessment | Booking confirmation |
| Orders | Requests, quotes, bookings | Driver GPS stream |
| Logistics | Shipments, legs, delivery attempts, POD | Organization role administration |
| Dispatch | Delivery jobs, assignments, candidate evaluation | Customer account identity |
| Fleet | Drivers, vehicles, qualifications, availability | Customer pricing ledger |
| Pricing/Finance | Rate rules, payment state, ledger, settlement | Route geometry ownership |
| Communications | Messages, notification delivery | Authorization source of truth |
| Governance | Verification, disputes, policy configuration, audit | Provider operational dispatch |

Modules communicate through explicit application interfaces and domain events. Direct database writes across module ownership boundaries are prohibited.

## 17.3 Proposed Technology Stack

| Layer | Technology Candidate | Notes |
|---|---|---|
| Web | Next.js + TypeScript | Services, Customer, Admin workspaces |
| UI | React + accessible component system | Shared design system |
| Web data | TanStack Query | Server state and cache invalidation |
| Web forms | React Hook Form + Zod | Client validation; server remains authoritative |
| Android | Kotlin + Jetpack Compose | Native Driver application |
| Android database | Room | Durable offline data |
| Android background work | WorkManager | Retry-safe background sync |
| Backend | NestJS + TypeScript | Modular monolith |
| Database | PostgreSQL + PostGIS | Transactional and spatial data |
| ORM/data access | Prisma or controlled SQL layer | Complex transactions/spatial queries may use explicit SQL |
| Cache | Redis | Cache and ephemeral coordination; not source of truth |
| Queue | BullMQ initially; evaluate broker at scale | Background jobs |
| Realtime | WebSocket or SSE | Selective live updates |
| Object storage | S3-compatible / MinIO | Documents and evidence |
| Maps | MapLibre client with provider adapters | Provider choice by market |
| Routing | OSRM/GraphHopper or managed adapter | Route eligibility requires separate validation |
| API contracts | OpenAPI | Generated clients and validation |
| Event contracts | AsyncAPI/JSON Schema | Versioned event schemas |
| Observability | OpenTelemetry, Prometheus, Grafana, Sentry | Logs, metrics, traces, errors |
| CI/CD | GitHub Actions | Build, test, scan, deploy |
| Containers/IaC | Docker, Terraform | Deployment profiles |

Exact package versions MUST be pinned in the repository after compatibility testing. This document intentionally avoids inventing unverified current version numbers.

## 17.4 Deployment Profiles

- **Shared SaaS:** shared application services with strict tenant isolation and configurable tenant boundaries.
- **Dedicated Cloud:** isolated deployment and/or data plane for enterprise customers.
- **Self-Hosted:** customer-controlled infrastructure with documented configuration, backup, upgrade, observability, and support requirements.

Business logic MUST remain consistent across deployment profiles. Differences belong in deployment configuration and approved integration adapters.

---

# 18. Quality Engineering and Test Strategy

## 18.1 Test Layers

- Unit tests for domain rules and state transitions.
- Integration tests for database transactions, outbox, payment adapters, and object storage.
- API contract tests generated from OpenAPI.
- Event contract tests for schema compatibility and consumer behavior.
- End-to-end web tests for key Business and Customer journeys.
- Android UI and instrumentation tests for driver workflows.
- Offline synchronization tests under network loss, retries, duplicate submission, and app process termination.
- Load tests for booking, dispatch, tracking, and list/query paths.
- Security tests for tenant isolation, object-level authorization, file uploads, and privilege escalation.
- Backup and restore exercises.

## 18.2 Critical Regression Scenarios

1. User from Tenant A cannot access Tenant B shipment by ID, search, export, or guessed URL.
2. Branch-scoped dispatcher cannot operate on out-of-scope branch resources.
3. Two dispatchers cannot create two active assignments for one single-assignment job.
4. Driver cannot accept an expired or revoked offer.
5. Driver with an expired required license is excluded from eligibility.
6. Vehicle with insufficient payload or dimensions fails cargo eligibility.
7. Repeated booking command with the same idempotency key creates one booking.
8. Repeated POD submission creates one effective completion.
9. Offline pickup operation replay is idempotent.
10. Offline event conflicting with newer server state is surfaced as conflict.
11. Event consumer can safely process the same event more than once.
12. Outbox publication failure does not lose committed domain state or event intent.
13. Payment timeout remains in a recoverable pending/unknown state.
14. Refund request is not represented as completed until provider confirmation.
15. Failed delivery cannot transition directly to delivered.
16. Public service search does not return paused or unverified restricted services.
17. Unauthorized document download is denied even with a guessed storage key.
18. Tracking stops when the authorized job tracking window closes.
19. Commerce disabled does not break cargo request and booking flows.
20. Currency precision and quote totals remain correct under tax/discount calculations.

## 18.3 Definition of Done

A feature is complete only when:

- Requirements and screen contracts are implemented.
- Domain invariants are enforced server-side.
- Permission checks are present at every relevant boundary.
- Unit and integration tests pass.
- API/event contracts are documented and validated.
- Error, empty, loading, and conflict states are handled.
- Audit and observability requirements are met.
- Accessibility and localization requirements are checked for affected screens.
- Security review is complete for sensitive operations.
- Operational documentation and migration/rollback guidance exist.
- Acceptance criteria are demonstrated in a test environment.

---

# 19. Acceptance Criteria and Release Gates

## 19.1 Product-Level Acceptance

| ID | Requirement | Acceptance Evidence |
|---|---|---|
| AC-PROD-001 | Three workspaces resolve from one identity model | User with multiple memberships can switch context without duplicate accounts |
| AC-PROD-002 | Logistics-only path is independent of Commerce | Cargo request, quote, booking, shipment, and delivery work with Commerce disabled |
| AC-PROD-003 | Provider onboarding is governed | Unverified provider cannot publish restricted services |
| AC-PROD-004 | Cargo requests are validated | Missing or prohibited cargo data is rejected with field/reason details |
| AC-PROD-005 | Customer can compare and accept quotes | Quote details and immutable snapshot are available after acceptance |
| AC-PROD-006 | Provider can manage shipment operations | Confirmed order can produce a shipment and delivery job |
| AC-PROD-007 | Dispatch prevents duplicate assignments | Concurrent dispatch test yields one active assignment |
| AC-PROD-008 | Driver can complete a delivery | Pickup, transit, POD, and delivered state are traceable |
| AC-PROD-009 | Customer can track shipment | Timeline and last location update are visible with correct authorization |
| AC-PROD-010 | Exceptions are supported | Failed delivery can be reviewed, retried, reassigned, or returned |

## 19.2 Workspace Screen Acceptance

| Screen ID | Minimum Acceptance Conditions |
|---|---|
| SH-GEN-001 | Only authorized workspace choices are shown; context switching clears stale data |
| SH-GEN-002 | Search result access repeats authorization; hidden resources do not leak metadata |
| SH-GEN-003 | Notifications respect authorization and read state persists |
| SO-001 | Widgets match source list filters and define metrics/timezone/currency |
| SO-002 | Verification state gates restricted service actions |
| SO-003 | Branch scope is enforced for all affected reads/writes |
| SO-004 | Owner lockout protections and invitation expiry are tested |
| SO-005 | Invalid service cannot be published |
| SO-006 | Shipment state transitions and audit history are visible |
| SO-007 | Order confirmation requires an accepted quote/fixed-price rule |
| SO-008 | Assignment is concurrency-safe and respects hard constraints |
| SO-009 | Expired mandatory driver credentials block eligibility |
| SO-010 | Vehicle capacity and documentation affect eligibility |
| SO-012 | Quote snapshot is immutable and arithmetically correct |
| SO-013 | Posted ledger entries cannot be edited or deleted through application APIs |
| DR-001 | Driver account, qualification, availability, and assignment states are distinct |
| DR-004 | Expired/stale offers cannot be accepted |
| DR-006 | Critical vehicle defect blocks trip start according to configured rules |
| DR-007 | Pickup records are idempotent and auditable |
| DR-008 | Stale GPS and route data are clearly indicated |
| DR-009 | POD follows configured evidence policy |
| DR-010 | Failed delivery creates an explicit failure record, not a delivered state |
| DR-013 | Offline queue exposes pending, rejected, and conflict states |
| CU-003 | Only eligible published services are bookable |
| CU-005 | Server validation blocks unsupported/prohibited cargo |
| CU-006 | Currency, price basis, validity, and assumptions are explicit |
| CU-007 | Repeated checkout cannot duplicate booking/payment intent |
| CU-009 | Shipment timeline is derived from persisted events/state |
| CU-010 | Last location time and stale status are visible |
| CU-011 | Refund request is distinguishable from completed refund |
| CU-013 | Commerce features are isolated and independently feature-gated |
| PA-002 | Reviewer decisions are reasoned and auditable |
| PA-003 | Policy changes have version and effective date |

## 19.3 API Acceptance

- OpenAPI schema validation passes in CI.
- All protected endpoints enforce authorization and tenant scope.
- Required commands support idempotency.
- Decimal amounts are encoded as strings.
- Date/time fields are ISO 8601 UTC.
- Errors use stable machine-readable codes.
- Pagination is bounded and deterministic.
- Rate limits exist for sensitive and abuse-prone operations.
- API compatibility checks prevent unapproved breaking changes.

## 19.4 Event Acceptance

- Every persisted domain transition that requires integration writes an outbox record in the same transaction.
- Consumers tolerate duplicate delivery.
- Event payloads do not expose credentials, OTP values, full payment data, or unnecessary personal information.
- Schema evolution is versioned and validated.
- Dead-letter queues and replay procedures are documented.
- Event lag and failure rates are observable.

## 19.5 Security Acceptance

- Automated cross-tenant read/write tests pass.
- Object-level authorization is tested on every critical resource family.
- Privileged role operations require appropriate authentication assurance.
- Document downloads are short-lived and authorization-checked.
- Sensitive logs and events are redacted/minimized.
- Security scan findings are triaged and release blockers resolved.

## 19.6 Release Gates

**Gate 0 — Specification Approval:** Product scope, actor model, critical workflows, permissions, and unresolved assumptions approved.

**Gate 1 — Architecture Approval:** Module boundaries, data model, tenancy approach, API conventions, event strategy, and deployment profile approved.

**Gate 2 — Foundation Readiness:** Authentication, tenant isolation, audit, CI/CD, observability, and baseline security tests pass.

**Gate 3 — Logistics MVP:** Provider onboarding, service catalog, cargo request, quote, booking, order, shipment, and basic dispatch pass end-to-end tests.

**Gate 4 — Driver Operations:** Android assignment acceptance, pickup, offline queue, delivery, and POD pass device/network tests.

**Gate 5 — Production Readiness:** Load, security, privacy, backup/restore, monitoring, runbooks, support, and market compliance approvals complete.

No release gate may be bypassed solely because a feature is visually complete.

---

# 20. Delivery Plan and Engineering Backlog

## 20.1 Workstream Sequence

| Workstream | Scope | Depends On |
|---|---|---|
| WS-01 Product and policy foundation | Launch market, provider model, cargo policy, commercial model | Product decisions |
| WS-02 Identity and tenancy | Users, organizations, memberships, RBAC/ABAC, workspace resolver | WS-01 |
| WS-03 Shared platform services | Documents, notifications, audit, task center, messaging | WS-02 |
| WS-04 Provider marketplace | Provider profile, services, coverage, verification | WS-02, WS-03 |
| WS-05 Cargo and orders | Cargo builder, validation, order requests | WS-04 |
| WS-06 Quotations and booking | Pricing rules, quotes, acceptance, booking | WS-05 |
| WS-07 Shipment operations | Shipment lifecycle, delivery jobs, timeline | WS-06 |
| WS-08 Dispatch and fleet | Drivers, vehicles, eligibility, assignment | WS-07 |
| WS-09 Driver Android | Assignments, inspections, pickup, trip, POD, sync | WS-08 |
| WS-10 Tracking and exceptions | Tracking, incidents, retries, returns | WS-09 |
| WS-11 Finance foundation | Payment adapters, invoices, ledger, settlement | WS-06, WS-07 |
| WS-12 Governance and scale | Admin, disputes, policy versions, enterprise deployment | Earlier workstreams |

## 20.2 Initial Backlog Epics

- EPIC-001: User Identity and Session Management.
- EPIC-002: Organization Onboarding and Membership.
- EPIC-003: Workspace Context and Capability Resolution.
- EPIC-004: Role and Permission Administration.
- EPIC-005: Provider Verification.
- EPIC-006: Service Catalog and Coverage.
- EPIC-007: Cargo Schema and Eligibility Engine.
- EPIC-008: Customer Cargo Request Builder.
- EPIC-009: Quotations and Pricing Snapshots.
- EPIC-010: Booking and Order Lifecycle.
- EPIC-011: Shipment and Delivery Job Lifecycle.
- EPIC-012: Driver and Vehicle Registry.
- EPIC-013: Dispatch Candidate Evaluation and Assignment.
- EPIC-014: Android Driver Execution.
- EPIC-015: Offline Synchronization.
- EPIC-016: POD and Delivery Exceptions.
- EPIC-017: Tracking and Notifications.
- EPIC-018: Payment Adapter and Financial Ledger Foundation.
- EPIC-019: Audit, Documents, and Governance.
- EPIC-020: Observability, Deployment, and Production Readiness.

## 20.3 First Implementation Milestone

The first implementation milestone SHOULD prove one complete vertical slice rather than many disconnected screens:

1. Customer submits a valid cargo request.
2. Provider receives the request and issues a quote.
3. Customer accepts the quote and confirms booking.
4. A shipment and delivery job are created.
5. Dispatcher assigns an eligible driver and vehicle.
6. Driver accepts the job and confirms pickup.
7. Driver submits POD.
8. Customer sees the delivered state and evidence.
9. Audit records and domain events exist for each critical transition.

This vertical slice is the primary architectural validation path for the MVP.

---

# 21. Repository Documentation Requirements

The implementation repository SHOULD use a monorepo layout with clear domain ownership:

```text
ddi-platform/
├── apps/
│   ├── business-web/
│   ├── customer-web/
│   ├── driver-android/
│   ├── platform-admin-web/
│   ├── api/
│   └── worker/
├── modules/
│   ├── identity/
│   ├── tenancy/
│   ├── marketplace/
│   ├── cargo/
│   ├── orders/
│   ├── logistics/
│   ├── dispatch/
│   ├── fleet/
│   ├── pricing/
│   ├── finance/
│   ├── documents/
│   ├── communications/
│   └── governance/
├── packages/
│   ├── api-contracts/
│   ├── event-contracts/
│   ├── shared-types/
│   ├── validation/
│   └── localization/
├── infrastructure/
│   ├── docker/
│   ├── terraform/
│   ├── deployment-profiles/
│   └── observability/
├── docs/
│   ├── product/
│   ├── architecture/
│   ├── adr/
│   ├── api/
│   ├── events/
│   ├── data-model/
│   ├── security/
│   ├── operations/
│   └── qa/
└── tests/
    ├── integration/
    ├── contract/
    ├── e2e/
    ├── load/
    └── security/
```

The repository MUST include:

- `README.md` with setup and architecture overview.
- `CONTRIBUTING.md` and coding standards.
- `docs/adr/` for approved architecture decisions.
- Versioned OpenAPI and AsyncAPI contracts.
- Database migration and rollback guidance.
- Threat model and security test plan.
- Environment variable reference without real secrets.
- Local development and test instructions.
- Deployment and recovery runbooks.

---

# 22. Architecture Decision Records Required

The following ADRs MUST be created and approved before relevant implementation work begins:

| ADR | Decision Topic | Required Resolution |
|---|---|---|
| ADR-001 | Workspace application distribution | Three clients vs unified client; web-first and Android scope |
| ADR-002 | Provider eligibility model | Organizations, independent providers, and verification differences |
| ADR-003 | Customer product scope | Logistics-only baseline and Commerce activation boundary |
| ADR-004 | Tenant isolation strategy | Tenant key model, database policies, and deployment isolation |
| ADR-005 | Authentication provider | OIDC provider, MFA, session lifecycle, account recovery |
| ADR-006 | Backend module boundaries | Module ownership and allowed inter-module interfaces |
| ADR-007 | Event transport | Initial outbox/queue implementation and future broker criteria |
| ADR-008 | Dispatch policy | Manual, assisted, and automatic dispatch constraints |
| ADR-009 | Payment model | Provider, capture timing, refunds, fees, settlement, custody limitations |
| ADR-010 | Location privacy | Tracking consent, operational windows, retention, customer visibility |
| ADR-011 | Cargo policy engine | Rule authoring, effective dates, approval, and exception governance |
| ADR-012 | Map and routing providers | Market coverage, licensing, offline behavior, cost, and fallback |
| ADR-013 | Document storage and retention | Object storage, scanning, retention, residency, and secure sharing |
| ADR-014 | Deployment tiers | Shared SaaS, dedicated cloud, self-hosted support boundaries |

---

# 23. Open Questions and Approval Register

These issues affect product scope or legal/operational design and must be resolved before implementation of the dependent capability.

| ID | Question | Proposed Default | Owner | Status |
|---|---|---|---|---|
| OQ-001 | Which country is the initial production market? | Select one launch market and validate all rules there | Product/Legal | Open |
| OQ-002 | Are independent carriers/drivers allowed at launch? | Hybrid architecture; market-specific activation | Product/Legal | Open |
| OQ-003 | Which transport modes are in MVP? | Road transport first, unless launch strategy requires otherwise | Product | Open |
| OQ-004 | Which cargo classes are permitted in MVP? | Common non-regulated cargo first; restricted classes disabled until approved | Product/Compliance | Open |
| OQ-005 | Which payment methods are supported? | One approved provider per launch market via adapter | Finance/Product | Open |
| OQ-006 | Does the platform charge commission, subscription, or both? | Configurable commercial model; no financial policy hard-coded | Product/Finance | Open |
| OQ-007 | Who bears insurance and cargo-loss liability? | Contract and market policy required before launch | Legal/Operations | Open |
| OQ-008 | What is the initial customer language set? | English plus launch-market languages; Arabic RTL readiness | Product | Open |
| OQ-009 | What location retention window applies? | Minimum required retention under market policy | Privacy/Legal | Open |
| OQ-010 | Is recipient OTP mandatory for all deliveries? | Policy-configurable by service and risk | Operations | Open |
| OQ-011 | Are multi-stop trips in MVP? | Model supports them; MVP may enable single-stop first | Product/Operations | Open |
| OQ-012 | Which enterprise deployment tier is required at launch? | Shared SaaS first unless a contracted customer requires otherwise | Product/Operations | Open |
| OQ-013 | Is Commerce enabled in the first release? | Disabled by default; independent extension | Product | Open |
| OQ-014 | Which service-level objectives are funded? | Provisional targets in Section 15 pending load and cost modeling | Architecture/Operations | Open |

---

# 24. Implementation Readiness Checklist

Implementation MUST NOT begin until the following minimum review items are approved:

- [ ] Product scope and launch market confirmed.
- [ ] Application distribution strategy approved.
- [ ] Provider eligibility and verification policy approved.
- [ ] MVP cargo and transport categories approved.
- [ ] Core user journeys accepted by Product and Operations.
- [ ] Screen contracts accepted by Web and Android leads.
- [ ] Permission matrix reviewed by Security and Product.
- [ ] Tenant isolation strategy approved and threat-modeled.
- [ ] Logical ERD reviewed by Backend and Data leads.
- [ ] OpenAPI contract baseline reviewed.
- [ ] Event catalog and delivery semantics reviewed.
- [ ] Financial and payment responsibilities reviewed by qualified stakeholders.
- [ ] Location privacy and consent policy reviewed.
- [ ] Launch-market compliance checklist completed.
- [ ] NFR targets and capacity assumptions validated.
- [ ] QA strategy and release gates approved.
- [ ] ADRs created for decisions required by the first implementation slice.

---

# 25. Final Specification Status

This document is **DDI Technical Specification v1.0 — Review Draft**. It defines a coherent proposed baseline for product workflows, workspace behavior, access control, logical data structures, API and event contracts, security, quality engineering, and release acceptance.

It does **not** authorize implementation by itself. Several product, market, legal, financial, and deployment decisions remain open. The next controlled step is stakeholder review, resolution of the approval register, creation of the required ADRs, and approval of the first vertical-slice implementation plan.

**End of Document**

---

# PART II — Expanded Production Blueprint (Global Android SaaS Platform)

> **Part II status:** Injected under Section 26.2. Sections 1–25 are unchanged. Part II is a *specification and execution-plan expansion*; it is not evidence that any code has been built. Every statement of "complete" in Part II refers to a document deliverable, never to shipped software (see Section 37).

---

# 26. Execution Charter, Injection Protocol, and Reconciliation

## 26.1 Role and Mission

Part II is written from the position of Principal Architect and Execution Lead. Its mission is to take the Part I baseline (DDI-TS-001) to a state in which a funded team can build, certify, and release a **Global Android Native SaaS Platform** across three connected infrastructure blocks:

| Block | Scope | Part II Section |
|---|---|---|
| **BE — Back-end** | Auth, RBAC/ABAC, tenancy, subscriptions and payments, APIs, jobs, notifications, hosting, monitoring, hardening | 30 |
| **FE — Front-end** | Native Android (Kotlin, Jetpack Compose): navigation, state, offline, accessibility, localization, RTL, performance | 31 |
| **DB — Database** | Schemas, relationships, indexing, migrations, backups, encryption, retention, scalability | 32 |

Three cross-cutting tracks run beside the blocks: **GP** (Google Play compliance, Section 34), **QA** (testing, Section 35), **RL** (release, Section 36).

## 26.2 Injection Protocol (binding on every later revision)

1. **Append-only.** Part I text is never rewritten or deleted. New content is added as new sections, new numbered rows (continuing existing ID series), or clearly marked addenda.
2. **ID continuity.** Existing IDs (SH-, SO-, DR-, CU-, PA-, J-, NFR-, ADR-, OQ-, EPIC-, WS-) keep their meaning. New IDs use new prefixes (GAP-, PH-, TRK-, CHK-, SUB-, FE-, BE-, DB-) so nothing collides.
3. **Preservation rule.** Any change that would alter existing working behavior is recorded as an ADR candidate and a changelog entry, never applied silently.
4. **Traceability rule.** Every new feature row MUST trace *screen → API → table* (Section 29). A feature without all three links is incomplete.
5. **Status honesty.** Each phase records COMPLETE / PENDING / BLOCKED separately (Section 37). Nothing is marked COMPLETE without its verification checklist passed.
6. **Decision gating.** Where Part I marks a decision *Open* or *Pending* (Sections 2, 22, 23), Part II proposes a default and flags the dependency; it does not treat the default as approved.

## 26.3 Reconciliation Findings (discovered while analyzing the uploaded file)

| ID | Finding | Evidence | Resolution |
|---|---|---|---|
| REC-001 | Revision row v1.1.0-draft and the Part II Notice describe Part II (Sections 26–38, Appendices A–D) as already injected, but the uploaded file ended at Section 25. | File ended at Section 25 "End of Document"; no Section 26 present. | This Part II supplies the declared Sections 26–38 and Appendices A–D, making the header statement true. |
| REC-002 | Document title block still reads "Technical Specification v1.0" while the revision table says 1.1.0-draft. | Lines 1–2 vs. line 22. | Left unchanged (Part I preserved). Canonical version for Part II is **1.1.0-draft**; title-block correction proposed as CHG-002 for the next approved revision. |
| REC-003 | The "End of Document" marker at the end of Section 25 closes Part I only. | Part II Notice, line 24. | Honored. Part II ends with its own marker in Section 38. |
| REC-004 | Part I Section 25 states the spec "does not authorize implementation." | Section 25. | Part II inherits this. The phased roadmap is gated: Phase 0 exists to clear the Section 24 checklist before Phase 1 code begins. |
| REC-005 | No source code, Gradle project, Room schemas, OpenAPI files, or Play Console state were provided. | Only the .md file was uploaded. | Part II cannot "preserve working code" it has not seen. It defines the preservation mechanism (Section 26.2, Appendix D) so the rule is enforceable when the repository is supplied. |

## 26.4 Scope Interpretation: Native Android SaaS vs. Part I's Multi-Client Baseline

Part I distributes the product across **web workspaces** (Business, Customer, Admin) and a **native Android driver application** (ADR-001, still Pending). The mission for Part II asks for a *Global Android Application Native SaaS Platform*. Part II reconciles the two without contradicting Part I:

- The **Driver app (DR-001 to DR-013)** is the first-class native Android deliverable and is fully specified in Section 31.
- Part II adds **Android-native counterparts for the Customer workspace (CU-)** and a **lightweight Android Owner/Dispatcher companion (SO- subset)** as *optional* modules, sequenced after the driver MVP (Phases 8–9). They reuse the same API and shared models, so no back-end duplication occurs.
- Web workspaces remain as in Part I. The back-end is client-agnostic.
- **ADR-001 impact:** this expansion proposes ADR-001 resolve to "three web workspaces + one multi-role native Android application with role-scoped modules." This is a *proposal*, flagged Pending.

---

# 27. Current-State Analysis and Inventory

This section is the full mapping required before any expansion. It is derived only from the uploaded specification.

## 27.1 Document Inventory

| Item | Count / Detail |
|---|---|
| Part I sections | 25 top-level, 100+ subsections |
| Workspaces | 4 (Services Owners, Drivers, Customers/Buyers, Platform Admin) + Shared Core |
| Screens | Shell 4 (SH-GEN-001..004), Owners 15 (SO-001..015), Drivers 13 (DR-001..013), Customers 13 (CU-001..013), Admin 5 (PA-001..005) = **50** |
| State machines | 7 (Order, Shipment, Delivery Job, Assignment, Quote, Payment, POD) |
| User journeys | 9 (J-001..J-009) |
| Logical entities | ~120 tables across 6 groups |
| API domains | 20 base-path groups; ~70 documented endpoints |
| Domain events | 27 in the initial catalog |
| NFRs | 12 (NFR-001..012) |
| ADRs required | 14 (ADR-001..014), all unresolved |
| Open questions | 14 (OQ-001..014), all Open |
| Epics / Workstreams | 20 epics / 12 workstreams |

## 27.2 Module Map (from Section 17.2) with Dependencies

| Module | Depends on | Depended on by |
|---|---|---|
| identity | none | every module (auth context) |
| tenancy | identity | every tenant-scoped module |
| marketplace | tenancy, documents | cargo, orders, pricing |
| cargo | marketplace, documents | orders, logistics, dispatch |
| orders | cargo, marketplace, pricing | logistics, finance |
| pricing | marketplace, cargo | orders, finance |
| logistics | orders, cargo | dispatch, tracking, finance |
| dispatch | logistics, fleet | driver app, notifications |
| fleet | tenancy, documents | dispatch |
| finance | orders, logistics, pricing | settlements, governance |
| documents | tenancy | nearly all |
| communications | identity | all notification producers |
| governance | tenancy, documents | policy gates in marketplace/cargo |

**Dependency rule check:** The graph above is acyclic. Cross-module coupling MUST remain via application interfaces and events (Section 17.2). Any proposed edge that creates a cycle is rejected at design review.

## 27.3 Driver Android Screen Inventory (the native Android core)

| ID | Screen | Primary API(s) | Offline? | Primary tables |
|---|---|---|---|---|
| DR-001 | Driver Home | `GET /drivers/me/assignments`, `PATCH /drivers/me/availability` | Read cache | `driver_availability`, `assignments` |
| DR-002 | Profile and Documents | `POST /documents/upload-sessions`, `/submit-review` | Queue upload | `driver_profiles`, `driver_documents`, `documents` |
| DR-003 | Availability and Schedule | `PATCH /drivers/me/availability` | Queue | `driver_availability` |
| DR-004 | Available Jobs | `GET /drivers/me/assignments` | Read cache | `assignments`, `delivery_jobs` |
| DR-005 | Assignment Detail | `POST /assignments/{id}/accept\|reject` | Queue (server-authoritative) | `assignments` |
| DR-006 | Vehicle Inspection | inspection submit | Queue | `vehicle_inspections` |
| DR-007 | Pickup Execution | `POST /delivery-jobs/{id}/pickup-confirmation` | Queue | `delivery_jobs`, `shipments`, `tracking_events` |
| DR-008 | Active Trip and Navigation | `POST /trips/{id}/start`, `/tracking/events` | Batch queue | `trips`, `trip_stops`, `tracking_events` |
| DR-009 | Delivery Confirmation and POD | `POST /delivery-jobs/{id}/proof-of-delivery` | Queue + resumable upload | `proofs_of_delivery`, `documents` |
| DR-010 | Incident / Failed Delivery | `/delivery-failure`, `POST /incidents` | Queue | `delivery_attempts`, `incidents` |
| DR-011 | Earnings and Payout Records | finance read | Read cache | `payouts`, `settlements` |
| DR-012 | Messages and Safety Center | conversations/messages | Partial | `conversations`, `messages` |
| DR-013 | Offline Queue and Sync Status | `POST /sync/operations` | Local-only view | local `pending_operations` |

## 27.4 Existing Contract Inventory (APIs, Events, MCP)

- **REST:** versioned under `/api/v1`, envelope and error mapping per Sections 9.3–9.4, idempotency per 9.8.
- **Events:** envelope per 10.2, outbox delivery per 10.4, privacy per 10.5.
- **MCP / agent contracts:** Part I defines **no MCP server or tool contracts**. For this platform, MCP is treated as an *optional operations/support integration layer* (Section 30.13), not a runtime dependency of the Android app. This is recorded as GAP-045 below, not as an existing contract.

## 27.5 Existing Data Schema Summary

Six entity groups (Identity/Tenancy, Provider/Marketplace, Customer/Cargo/Orders/Quotations, Shipment/Execution, Fleet/Driver, Finance/Documents/Communication/Governance). Notable design commitments already made in Part I and **preserved**: tenant scope on every organization-owned row; immutable quote snapshots; append-only POD, audit, and posted ledger entries; transactional outbox; actor+key idempotency records; fixed-precision decimals for money.

---

# 28. Gap Register (Missing Production Components)

Each gap is added by **injection**. "Injected at" names the section where the component is specified. Severity: **S1** launch-blocking, **S2** needed for scale or commercial operation, **S3** hardening/optimization.

## 28.1 Back-end Gaps

| ID | Missing component | Why it matters | Sev | Injected at |
|---|---|---|---|---|
| GAP-001 | SaaS subscription plan model (plans, entitlements, seats, trials, proration) | Part I has commission/finance records but no subscription entity set; OQ-006 leaves model open | S1 | 30.5, 32.4 |
| GAP-002 | Google Play Billing integration and entitlement verification | Play requires Play Billing for in-app digital subscriptions | S1 | 30.5, 34.4 |
| GAP-003 | Entitlement enforcement middleware | Feature gating per plan | S1 | 30.5 |
| GAP-004 | Device registry and push token management | Needed for FCM, device-bound sync | S1 | 30.8, 32.4 |
| GAP-005 | Rate limiting and abuse protection policy | Not specified beyond status mapping | S1 | 30.11 |
| GAP-006 | Background job catalog, schedules, retries, dead-letter handling | BullMQ named but no job inventory | S1 | 30.7 |
| GAP-007 | Notification service: channel routing, templates, preferences, quiet hours | Only notification entity exists | S1 | 30.8 |
| GAP-008 | Webhook ingestion hardening (signature, replay, ordering) for payment providers | Adapter boundary only | S1 | 30.5 |
| GAP-009 | Secrets management and key rotation procedure | Only "no real secrets" in repo | S1 | 30.12 |
| GAP-010 | Account deletion and data-export workflow | Play and privacy law expectations | S1 | 30.14, 34.2 |
| GAP-011 | Hosting reference topology per deployment profile | Profiles named, not designed | S2 | 30.10 |
| GAP-012 | Feature flag service with kill switches | "Behind feature flag" used but not specified | S2 | 30.9 |
| GAP-013 | Remote config for Android (minimum version, forced update) | Release safety | S2 | 30.9, 36.6 |
| GAP-014 | Tenant-level quotas and fair-use limits | Multi-tenant stability | S2 | 30.4 |
| GAP-015 | Search indexing service contract | `service.published` consumer unspecified | S2 | 30.7 |
| GAP-016 | Reporting/analytics pipeline and warehouse boundary | Metrics defined, pipeline not | S2 | 30.15 |
| GAP-017 | Admin support tooling (impersonation with audit, break-glass) | Support Agent actor exists, tooling does not | S2 | 30.14 |
| GAP-018 | API versioning and deprecation policy | `/v1` only | S2 | 30.2 |
| GAP-019 | Tax and invoicing locale rules per market | OQ-001 dependent | S2 | 30.5 |
| GAP-020 | Disaster recovery topology and failover runbook | NFR-008 asks for values | S2 | 30.10, 32.9 |

## 28.2 Front-end Gaps

| ID | Missing component | Sev | Injected at |
|---|---|---|---|
| GAP-021 | Android project architecture (modules, layers, DI) | S1 | 31.1 |
| GAP-022 | Navigation graph and deep-link contract | S1 | 31.3 |
| GAP-023 | State management standard (UDF, ViewModel, StateFlow) | S1 | 31.4 |
| GAP-024 | Room schema, migrations, and encrypted storage design | S1 | 31.5, 32.6 |
| GAP-025 | Sync engine design (WorkManager, ordering, backoff, conflicts) | S1 | 31.6 |
| GAP-026 | Foreground location service and permission flow compliant with Play policy | S1 | 31.7, 34.3 |
| GAP-027 | Camera, signature, barcode capture for pickup/POD | S1 | 31.8 |
| GAP-028 | Localization pipeline and RTL verification (OQ-008) | S1 | 31.10 |
| GAP-029 | Accessibility standard for Compose (TalkBack, touch targets, contrast) | S1 | 31.9 |
| GAP-030 | Design system tokens and component library | S2 | 31.2 |
| GAP-031 | Performance budgets (startup, jank, memory, battery) | S2 | 31.11 |
| GAP-032 | Crash/ANR reporting and in-app diagnostics | S2 | 31.12 |
| GAP-033 | In-app update and forced-update UX | S2 | 31.13 |
| GAP-034 | Map rendering with offline tiles policy (ADR-012) | S2 | 31.7 |
| GAP-035 | Biometric app lock and secure session UX | S2 | 31.12 |
| GAP-036 | Tablet and foldable adaptive layouts | S3 | 31.9 |

## 28.3 Database Gaps

| ID | Missing component | Sev | Injected at |
|---|---|---|---|
| GAP-037 | Subscription, entitlement, device, push-token, consent, feature-flag, quota tables | S1 | 32.4 |
| GAP-038 | Partitioning strategy for `tracking_events`, `audit_logs`, `outbox_events` | S1 | 32.7 |
| GAP-039 | Index catalog beyond the generic rule in 8.4 | S1 | 32.5 |
| GAP-040 | Migration policy (expand/contract, rollback) | S1 | 32.8 |
| GAP-041 | Backup, PITR, and restore-test schedule | S1 | 32.9 |
| GAP-042 | Encryption scheme (at rest, field-level, key hierarchy) | S1 | 32.10 |
| GAP-043 | Retention schedule per data class (OQ-009 dependent) | S1 | 32.11 |
| GAP-044 | Read-replica and scaling plan | S2 | 32.12 |

## 28.4 Integration and Cross-cutting Gaps

| ID | Missing component | Sev | Injected at |
|---|---|---|---|
| GAP-045 | MCP/agent integration contract (optional ops layer) | S3 | 30.13 |
| GAP-046 | Shared model generation pipeline (OpenAPI → Kotlin/TS) | S1 | 29.3 |
| GAP-047 | Feature-to-screen-to-API-to-table traceability matrix | S1 | 29.4 |
| GAP-048 | Environment matrix (dev/staging/prod) and config reference | S1 | 36.2 |
| GAP-049 | Google Play compliance package | S1 | 34 |
| GAP-050 | Load, security, and chaos test plans with thresholds | S1 | 35 |
| GAP-051 | CI/CD pipeline, staged rollout, rollback | S1 | 36 |
| GAP-052 | Incident response and on-call process | S2 | 36.9 |

**Gap totals:** 52 gaps — 32 S1 (launch-blocking), 18 S2, 2 S3.

---

# 29. Unified Architecture: Connecting the Three Blocks

## 29.1 Layered View

```text
┌───────────────────────── FE: Android (Kotlin / Compose) ─────────────────────────┐
│  UI (Compose)  →  ViewModel (StateFlow)  →  Domain use cases  →  Repository       │
│                                                     │              │              │
│                                              Room (encrypted)   Retrofit/OkHttp    │
│                                              pending_operations  (generated client)│
└──────────────────────────────────────────────┬────────────────────┬───────────────┘
                                               │ HTTPS + cert pinning (OpenAPI v1)
┌──────────────────────────── BE: Modular Monolith ─────────────────┴───────────────┐
│  API gateway/edge → AuthN → Workspace resolver → AuthZ (RBAC+ABAC) → Entitlements  │
│  Module application services → Domain → Repositories → Outbox                      │
│  Worker process: outbox relay, jobs, notifications, reconciliation                 │
└──────────────────────────────────────────────┬─────────────────────────────────────┘
                                               │ SQL (tenant-scoped) + object storage
┌──────────────────────────── DB: PostgreSQL + PostGIS ──────────────────────────────┐
│  Tenant-scoped schemas, RLS (defense in depth), partitions, PITR backups, KMS keys │
└─────────────────────────────────────────────────────────────────────────────────────┘
```

## 29.2 Single Source of Truth (SSOT) Rules

| Concern | SSOT | Everyone else |
|---|---|---|
| Domain state (orders, shipments, assignments) | PostgreSQL, written only by owning module | Android Room is a **cache plus pending-operation queue**; it never decides state |
| API shape | OpenAPI document in `packages/api-contracts` | Kotlin and TypeScript clients are generated, never hand-edited |
| Event shape | AsyncAPI/JSON Schema in `packages/event-contracts` | Consumers validate against it |
| Permission keys | `permissions` table seeded from a versioned permission manifest | Clients read capabilities from `GET /workspaces`; they do not hard-code policy |
| Entitlements | Subscription module (server) | Android shows or hides; server enforces |
| Localization strings | `packages/localization` source catalog | Android and web consume exported resources |
| Enumerations and reason codes | Shared types package | Generated for Kotlin and TS |

## 29.3 Shared Model Pipeline (GAP-046)

1. OpenAPI spec is authored or generated from back-end decorators, then **linted** and diffed for breaking changes in CI.
2. A generator emits the Kotlin client and DTOs (Android) and the TS client (web) into versioned artifacts.
3. Mappers convert DTO → domain → Room entity inside the Android data layer only. UI never sees DTOs.
4. A **contract test** replays recorded request/response pairs against the live back-end in CI; drift fails the build.
5. Offline envelope (Section 13.2) is a shared schema so that the Android encoder and server validator use the same definition.

## 29.4 Traceability Matrix (every feature: interface → API → data)

Rule: each row MUST be filled before its feature enters a phase's "complete" set. The matrix below seeds the vertical slice from Section 20.3 and the driver screens; later phases extend it.

| Feature | Screen | Endpoint | Permission / Guard | Tables written | Event emitted |
|---|---|---|---|---|---|
| Submit cargo request | CU-005 | `POST /cargo`, `POST /orders` | Customer owner | `cargo_profiles`, `cargo_items`, `orders`, `outbox_events` | `cargo.created` |
| Validate eligibility | CU-005 | `POST /cargo/{id}/validate` | Owner/provider scope | `cargo_eligibility_assessments` | `cargo.validated` |
| Issue quote | SO-007/012 | `POST /orders/{id}/quotes` | provider authorized | `quotes`, `quote_lines` | `quote.issued` |
| Accept quote | CU-006/007 | `POST /quotes/{id}/accept` (idempotent) | Customer owner | `bookings`, `payment_intents` | `quote.accepted`, `booking.confirmed` |
| Create job | SO-006 | `POST /shipments/{id}/delivery-jobs` | `dispatch.job.create` | `delivery_jobs` | `delivery_job.created` |
| Assign driver | SO-008 | `POST /delivery-jobs/{id}/assignments` | `dispatch.assignment.create` | `assignments` | `assignment.offered` |
| Accept assignment | DR-005 | `POST /assignments/{id}/accept` | Assigned driver | `assignments` | `assignment.accepted` |
| Confirm pickup | DR-007 | `POST /delivery-jobs/{id}/pickup-confirmation` | Assigned driver; idempotent | `delivery_jobs`, `shipments`, `tracking_events` | `shipment.picked_up` |
| Stream location | DR-008 | `POST /tracking/events` | Authorized device | `tracking_events` | `tracking.location_received` |
| Submit POD | DR-009 | `POST /delivery-jobs/{id}/proof-of-delivery` | Assigned driver; idempotent | `proofs_of_delivery`, `documents` | `proof_of_delivery.submitted` |
| Delivered state visible | CU-009 | `GET /shipments/{id}` | Scoped participant | read-only | `shipment.delivered` |
| Offline replay | DR-013 | `POST /sync/operations` | Registered device | per-operation | per-operation |
| Subscribe to plan *(new)* | FE-SUB-01 | `POST /subscriptions/play-purchases/verify` | Org owner | `subscriptions`, `entitlements` | `subscription.activated` |
| Register device *(new)* | DR-001 (first launch) | `POST /devices` | Authenticated | `devices`, `push_tokens` | `device.registered` |
| Delete account *(new)* | FE-ACC-01 | `POST /users/me/deletion-requests` | Self | `deletion_requests` | `account.deletion_requested` |

**New event types introduced by Part II** (appended to the catalog in 10.3, not replacing it): `subscription.activated`, `subscription.renewed`, `subscription.lapsed`, `entitlement.changed`, `device.registered`, `account.deletion_requested`, `account.deleted`, `consent.recorded`.

## 29.5 Integration Points Register

| ID | From | To | Mechanism | Failure behavior |
|---|---|---|---|---|
| INT-01 | Android | API | HTTPS REST, generated client | Retry with backoff; queue if mutating and driver-scoped |
| INT-02 | Android | API | `/sync/operations` batch | Per-operation result; conflicts surfaced in DR-013 |
| INT-03 | Android | FCM | Push token via `/devices` | Token refresh on change; poll fallback |
| INT-04 | Android | Play Billing | Billing library | Purchase pending state shown; server verification mandatory |
| INT-05 | API | Play Developer API | Server-side purchase verification | Retry; entitlement unchanged until verified |
| INT-06 | API | Payment provider (freight payments) | Adapter | Normalized states; raw status stored |
| INT-07 | Provider | API | Signed webhooks | Reject unsigned; idempotent replay |
| INT-08 | API | Object storage | Pre-signed upload/download | Short-lived URLs; checksum verify |
| INT-09 | API | Maps/routing | Provider adapter | Fallback provider per ADR-012 |
| INT-10 | Worker | FCM/email/SMS | Notification service | Dead-letter on permanent failure |
| INT-11 | Outbox | Event consumers | Relay worker | At-least-once; consumers idempotent |
| INT-12 | Ops tooling | API | Optional MCP server (read-mostly) | Never in the driver hot path |

> **Billing clarity (important):** two distinct money flows exist and MUST NOT be conflated. (a) **SaaS subscription fees** paid by organizations to the platform: digital entitlement purchased in the Android app goes through Google Play Billing; (b) **Freight payments** for physical delivery services paid by customers: these are real-world services and use the payment-provider adapter (INT-06), consistent with Part I Section 2 financial custody decision. Part II treats this split as a Play-policy-sensitive design decision and requires legal/Play-policy confirmation (OQ-P2-02).

---

# 30. Back-end Block (BE)

## 30.1 Principles

Modular monolith (ADR-006), separately deployable **API** and **worker** processes, PostgreSQL system of record, Redis for ephemeral coordination only, outbox for events. All additions below sit inside existing module boundaries or in two **new modules** that Part II proposes: `subscriptions` (billing/entitlements) and `devices` (device registry, push, remote config). Neither module writes tables owned by another module.

## 30.2 API Governance (GAP-018)

- Versioning: URL major version (`/api/v1`). Additive changes only within a major version. Removing or retyping a field requires `/v2` plus a deprecation window.
- Deprecation: `Deprecation` and `Sunset` response headers; minimum support window of **two released Android versions or 6 months, whichever is longer**, because installed apps update slowly.
- Minimum client version: `X-Client-Version` and `X-Client-Platform` headers accepted on every request; server returns `426 Upgrade Required` with an error code when the installed app is below the enforced minimum (pairs with 31.13).
- Contract tests and breaking-change diff are mandatory CI gates (29.3).

## 30.3 Authentication and Sessions (extends 14.1, ADR-005)

| Item | Specification |
|---|---|
| Protocol | OIDC with PKCE for the Android app; no embedded credential flows beyond the provider's hosted/native SDK |
| Tokens | Short-lived access token; rotating refresh token with reuse detection (reuse revokes the session family) |
| Storage on device | Refresh token in Android Keystore-backed encrypted storage; never in plain SharedPreferences or logs |
| MFA | Required for Organization Owner/Admin, Finance Manager, Platform roles; optional but encouraged for drivers (policy-configurable) |
| Step-up | Required for role changes, payout destination changes, account deletion, plan changes |
| Device binding | Sessions optionally bound to a registered device (`devices`) for driver sync endpoints |
| Recovery | Verified-channel recovery with cooldown and notification to existing channels |
| Lockout | Progressive delay and alerting; no permanent lockout by anonymous attackers |
| Revocation | Server-side session revocation takes effect within the access-token lifetime |

## 30.4 Authorization, RBAC/ABAC, and Multi-tenancy (extends Section 7 and 3.3)

1. **Request pipeline order is fixed:** authenticate → resolve workspace → check membership status → evaluate permission (RBAC) → evaluate resource relationship/scope (ABAC: branch, team, assignment ownership, participant) → check entitlement → execute.
2. **Tenant key** on every organization-owned table. Repositories require a tenant context object; a repository call without it fails at compile time or at start-up wiring, not at runtime query time.
3. **Row-level security** enabled as defense in depth on tenant tables; the application database role is non-superuser and does not bypass RLS. Break-glass uses a separate audited role.
4. **Cross-tenant disclosure paths** are enumerated and finite: published service profile, shared shipment participant view, recipient secure flow. Anything else is denied by default.
5. **Tenant quotas (GAP-014):** per-plan limits on seats, vehicles, drivers, monthly shipments, storage, API rate. Exceeding a quota returns a typed error `QUOTA_EXCEEDED` with the plan upgrade hint; it never silently drops data.
6. **Noisy-neighbor control:** per-tenant rate buckets and queue fairness (weighted per-tenant job queues).
7. **Authorization test oracle:** a permission matrix test generates every role × endpoint combination from Section 7.3 and asserts allow/deny. Matrix drift fails CI.

## 30.5 Subscription, Entitlement, and Payment Logic (GAP-001/002/003/008/019)

### 30.5.1 Subscription model (new module `subscriptions`)

| Concept | Rule |
|---|---|
| Plan | Versioned catalog item: key, tier, billing period, price per market, entitlement set. Prices are display data; the store/provider is the charge authority |
| Subscription | One active subscription per organization (or per independent provider); states: `TRIAL`, `ACTIVE`, `GRACE`, `ON_HOLD`, `PAUSED`, `CANCELLED`, `EXPIRED`, `REFUNDED` |
| Entitlement | Derived, cached, server-authoritative set of feature flags and numeric limits (seats, vehicles, shipments/month) |
| Source | `GOOGLE_PLAY`, `WEB_PROVIDER` (for web-purchased plans where policy allows), `CONTRACT` (enterprise invoice) |
| Proration/upgrades | Handled by the source; the server records outcome and recomputes entitlements |

Illustrative tiering for planning (commercial values are Product decisions under OQ-006, not fixed here): **Starter** (independent provider, 1 driver), **Growth** (small fleet), **Scale** (multi-branch), **Enterprise** (contract, dedicated profile).

### 30.5.2 Google Play Billing flow (INT-04/05)

1. App queries product details and launches the purchase flow.
2. App sends the purchase token to `POST /api/v1/subscriptions/play-purchases/verify` (new endpoint).
3. Server verifies the token with the Play Developer API, binds it to the organization, stores `subscriptions` and recomputes `entitlements`.
4. Server **acknowledges** the purchase within the platform's required window (unacknowledged purchases are refunded by the store).
5. Real-time developer notifications (Pub/Sub) feed renewals, grace, hold, cancel, refund, revoke events into an idempotent handler.
6. Entitlements change only from server-verified state; the client never self-grants.
7. Restore: `POST /subscriptions/restore` re-verifies existing tokens for a signed-in organization owner.

### 30.5.3 Entitlement enforcement

- Middleware reads cached entitlements (Redis with DB fallback) and rejects gated operations with `403 ENTITLEMENT_REQUIRED` and a machine-readable `required_feature`.
- Grace behavior: during `GRACE`, all features remain; during `ON_HOLD`, read-only plus ability to complete in-flight deliveries (a driver mid-delivery MUST NOT be locked out by a billing event).
- Safety rule: **billing state MUST NOT block safety features** (incident reporting, SOS/safety center DR-012, POD submission for an active job).

### 30.5.4 Freight payments and ledger (extends SO-013, Section 5.6)

- Payment adapter interface: `createIntent`, `authorize`, `capture`, `void`, `refund`, `getStatus`, `verifyWebhook`.
- Webhook hardening (GAP-008): signature verification, timestamp tolerance, replay cache, out-of-order tolerance via provider event version, idempotent processing keyed by provider event ID.
- Ledger: double-entry, balanced per `transaction_group_id`, immutable once posted; corrections by reversal. Reconciliation job compares provider reports to `payment_transactions` daily and raises a discrepancy case.
- Money type: fixed-precision decimal with ISO 4217 currency; no floating point anywhere, including Kotlin (use `BigDecimal`).
- Tax/invoice (GAP-019): per-market tax profile and invoice numbering sequence configured in the market configuration (Section 2.1); no tax rule hard-coded.
- Custody: unchanged from Part I. DDI records state; it does not hold funds unless separately licensed.

## 30.6 API Additions (appended to Section 9.6; existing endpoints unchanged)

| Method | Endpoint | Purpose | Authorization | Idempotent |
|---|---|---|---|---|
| POST | `/api/v1/devices` | Register device, platform, app version, push token | Authenticated | Yes (device ID) |
| DELETE | `/api/v1/devices/{id}` | Unregister device on sign-out | Self | Yes |
| PUT | `/api/v1/devices/{id}/push-token` | Rotate FCM token | Self | Yes |
| GET | `/api/v1/config/client` | Remote config: min version, flags, limits | Authenticated or pre-auth minimal | n/a |
| GET | `/api/v1/subscriptions/current` | Current plan and entitlements | Org member | n/a |
| POST | `/api/v1/subscriptions/play-purchases/verify` | Verify Play purchase | Org owner | Yes (purchase token) |
| POST | `/api/v1/subscriptions/restore` | Re-verify purchases | Org owner | Yes |
| GET | `/api/v1/plans` | Available plans for market | Authenticated | n/a |
| POST | `/api/v1/users/me/deletion-requests` | Start account deletion | Self + step-up | Yes |
| GET | `/api/v1/users/me/data-export` | Request data export | Self | Yes |
| POST | `/api/v1/consents` | Record consent (location, marketing, terms) | Authenticated | Yes |
| GET | `/api/v1/notifications/preferences` / `PUT` | Channel and quiet-hour preferences | Self | n/a |
| POST | `/api/v1/webhooks/play-rtdn` | Play real-time developer notifications intake | Signed by Pub/Sub | Yes |
| GET | `/api/v1/health/live`, `/health/ready` | Probes | Internal | n/a |

Every addition follows the standard envelope (9.3), error mapping (9.4), and header rules (9.2).

## 30.7 Background Jobs Catalog (GAP-006, GAP-015)

| Job | Trigger | Retry / Backoff | Dead-letter action | Owner module |
|---|---|---|---|---|
| Outbox relay | Continuous | Exponential, unlimited for transient | Alert after N failures | platform |
| Assignment reservation expiry | Timer per offer | None (idempotent) | n/a | dispatch |
| Quote expiry | Scheduled | Retry 3 | Alert | orders |
| Document malware scan and MIME validation | On upload complete | Retry 5 | Quarantine + alert | documents |
| Document expiry reminders | Daily | Retry 3 | n/a | fleet / documents |
| Verification SLA reminder | Hourly | Retry 3 | n/a | governance |
| Tracking projection and ETA | On `tracking.location_received` | Retry 3 | Drop with metric (derived data) | logistics |
| Delay detection | Every minute | Retry 3 | Alert | logistics |
| Payment reconciliation | Daily | Retry 5 | Discrepancy case | finance |
| Settlement batch | Per schedule | Retry 5, manual resume | Finance alert | finance |
| Play subscription sync (backstop to RTDN) | Hourly | Retry 5 | Alert | subscriptions |
| Entitlement recompute | On subscription event | Retry 5 | Alert | subscriptions |
| Push notification fan-out | On notification created | Retry 3, then fallback channel | Mark failed | communications |
| Search index update | On `service.published/paused` | Retry 5 | Reindex job | marketplace |
| Data retention purge | Nightly | Retry 3 | Alert; never partial purge without log | governance |
| Account deletion executor | Scheduled after grace | Retry 5 | Manual review | identity |
| Backup verification | Weekly | n/a | Page on failure | operations |
| Analytics export | Hourly | Retry 3 | n/a | analytics |

Jobs MUST be idempotent, carry correlation IDs, have per-job timeouts, and expose queue depth and age as metrics (Section 16).

## 30.8 Notifications and Device Registry (GAP-004, GAP-007)

- **Channels:** push (FCM), email, SMS (policy- and cost-gated), in-app center (SH-GEN-003).
- **Routing:** category → channel policy with user preferences and quiet hours; **safety and assignment-offer categories can override quiet hours** for drivers who are online.
- **Payload privacy:** push payloads carry identifiers and generic text only; sensitive cargo, financial, or personal data are fetched after authentication (consistent with SH-GEN-003 and 10.5).
- **High-priority delivery:** assignment offers use high-priority messages; the app also polls on foreground and via WorkManager as a fallback because push is best-effort.
- **Templates:** localized, versioned, with variable validation; no free-text injection of untrusted content into templates.
- **Token hygiene:** invalid-token responses from FCM remove the token; tokens are scoped to `devices` and deleted on sign-out and account deletion.

## 30.9 Feature Flags and Remote Config (GAP-012, GAP-013)

- Flags evaluated server-side per tenant, plan, market, and percentage; Android receives a signed, cached snapshot from `/config/client`.
- Required flags at launch: `dispatch.auto`, `commerce.enabled`, `tracking.customer_live`, `driver.otp_required`, `subscriptions.play_billing`, `app.min_version`, `app.force_update`.
- **Kill switch discipline:** every risky feature has a documented kill switch and a tested off-state.
- Flags are not a substitute for authorization; they only toggle availability.

## 30.10 Hosting and Deployment Topology (GAP-011, GAP-020)

| Profile | Reference topology |
|---|---|
| Shared SaaS (launch default) | Container platform in one primary region; managed PostgreSQL with HA standby and PITR; managed Redis; S3-compatible object storage with versioning; CDN for static assets; separate API and worker deployments; WAF at the edge |
| Dedicated Cloud | Same stack in an isolated account/project and data plane per customer |
| Self-Hosted | Documented Helm/Compose profile with the same images; customer owns infrastructure and backups |

- Environments: `dev`, `staging` (production-like, synthetic data), `prod`. Production data never enters lower environments except masked/synthetic.
- **Data residency:** market configuration pins a tenant's primary data region; cross-region replication only where policy permits.
- **DR:** warm standby in a second region for the managed database and object-storage replication; RPO/RTO values are *declared targets* to be confirmed by exercise (Section 32.9, NFR-008). Initial planning targets (to be validated, not guaranteed): RPO ≤ 15 min, RTO ≤ 4 h for Shared SaaS.
- Autoscaling on CPU and queue depth for workers; connection pooling in front of PostgreSQL.

## 30.11 Security Hardening (extends Section 14)

| Area | Control |
|---|---|
| Transport | TLS 1.2+ (prefer 1.3); HSTS; Android certificate pinning with backup pin and rotation runbook |
| Input | Schema validation at the edge (Zod/OpenAPI); size limits; reject unknown fields on mutating endpoints |
| Injection | Parameterized queries only; explicit review of any raw SQL (PostGIS queries) |
| Rate limiting (GAP-005) | Per IP, per user, per tenant, per endpoint class; stricter on auth, OTP, upload-session, and webhook endpoints |
| Abuse | Velocity checks on registration, OTP, quote spam, location-batch floods; CAPTCHA/attestation on public endpoints where needed |
| App attestation | Play Integrity API verdict required for sensitive mutations (sign-up, payout change, device registration); degraded mode defined for verdict failures |
| Secrets (GAP-009) | Secret manager; rotation schedule; no secrets in images or repos; secret scanning in CI |
| Dependencies | SBOM per build; dependency and container image vulnerability scan; license check |
| Logging | Structured, PII-redacted; no tokens, OTPs, full addresses, or payment data in logs |
| Admin | Impersonation and break-glass access require reason, time-box, step-up, and are fully audited |
| Uploads | Pre-signed URLs, content-type allowlist, size caps, malware scan before availability |
| Headers | Standard secure headers on any web-facing surface |
| Pen test | External penetration test before launch and after major releases |

## 30.12 Key Management (GAP-009)

- KMS-managed master keys; envelope encryption for field-level secrets (payout details, document metadata that is sensitive).
- Rotation: data keys at least annually or on incident; signing keys for tokens on a published schedule with overlap.
- Key access is role-limited and logged; production keys are not reachable from developer workstations.

## 30.13 MCP and Agent Integration Layer (GAP-045, optional)

Purpose: allow support/ops staff or authorized AI assistants to query platform state without direct database access.

| Rule | Specification |
|---|---|
| Position | Sits **beside** the API as an internal service; never in the Android request path |
| Tools (initial, read-mostly) | `get_shipment_status`, `list_unassigned_jobs`, `get_org_subscription`, `search_support_tickets`, `get_audit_trail` |
| Write tools | Disabled by default; any write tool requires human confirmation, a scoped service identity, and an audit entry |
| AuthZ | Same permission checks as the API; the MCP server holds no standing super-privileges |
| Data minimization | Responses redact personal data unless the operator's purpose and permission justify it |
| Prompt-injection posture | Content from tickets, messages, or documents is data, never instructions; tool outputs are length-limited and sanitized |

This layer is low priority (S3) and may be deferred without affecting launch.

## 30.14 Privacy Operations (GAP-010, GAP-017)

- **Account deletion:** request → step-up auth → grace period (configurable, e.g. 14 days) → executor removes or anonymizes personal data. Records the platform must retain (financial ledger, audit, legal-hold, safety incidents) are retained under their schedule and detached from direct identifiers where permitted. The user is told what is retained and why.
- **Data export:** machine-readable archive of the user's own data, generated asynchronously and delivered via short-lived secure link.
- **Consent ledger:** location tracking, marketing, terms/privacy versions recorded with timestamp, version, and source.
- **Support access:** purpose-limited, logged; sensitive-field access requires a case reference.

## 30.15 Monitoring and Alerting (extends Section 16)

| Layer | Signals | Example alert |
|---|---|---|
| Edge/API | RED metrics per endpoint class, 4xx/5xx ratio | 5xx > 1% for 5 min (NFR-003) |
| Database | Connections, replication lag, slow queries, bloat, lock waits | Replication lag > threshold |
| Queues | Depth, age of oldest message, failure rate | Oldest outbox event > 60 s |
| Business | Assignment accept rate, POD success rate, sync failure rate, payment failure rate | POD failure spike |
| Mobile | Crash-free users/sessions, ANR rate, sync backlog, app version distribution | Crash-free < threshold after release |
| Subscriptions | RTDN lag, verification failures | Verification failures spike |
| Security | Auth failures, token reuse, webhook signature failures, WAF blocks | Token reuse detected |

SLOs map to NFR-001..003 with error-budget policy: if the budget is exhausted, feature releases pause until reliability work restores it.

---

# 31. Front-end Block (FE): Native Android (Kotlin, Jetpack Compose)

## 31.1 Application Architecture (GAP-021)

- **Language/UI:** Kotlin, Jetpack Compose, Material 3.
- **Pattern:** Unidirectional data flow. `Composable` → `ViewModel` (exposes `StateFlow<UiState>`, accepts `UiEvent`) → `UseCase` → `Repository` → (Room | Remote).
- **Modules (Gradle):**

```text
android/
├── app/                      # entry, nav host, DI wiring, flavors
├── core/
│   ├── designsystem/         # theme, tokens, shared composables
│   ├── common/               # result types, dispatchers, time, money
│   ├── network/              # OkHttp, auth interceptor, generated API client
│   ├── database/             # Room, DAOs, migrations, encryption
│   ├── sync/                 # operation queue, WorkManager workers
│   ├── location/             # fused location, foreground service
│   ├── media/                # camera, signature, barcode, compression
│   ├── security/             # Keystore, biometric, integrity, pinning
│   └── analytics/            # crash, performance, events (consent-aware)
├── feature/
│   ├── auth/  workspace/  home/  jobs/  pickup/  trip/
│   ├── pod/  incident/  documents/  earnings/  messages/
│   ├── subscription/  settings/  account/
│   └── customer/  owner/     # optional modules (Phases 8-9)
└── build-logic/              # convention plugins, version catalog
```

- **DI:** Hilt. **Async:** Coroutines/Flow. **Serialization:** kotlinx.serialization (generated DTOs). **Images:** Coil. **Maps:** MapLibre adapter (ADR-012).
- **Rule:** `feature` modules depend on `core` modules, never on each other; cross-feature navigation goes through the navigation contract (31.3).
- **Build:** version catalog, pinned dependencies (consistent with Part I's "pin after compatibility testing"), Gradle configuration cache, R8 shrinking with tested keep rules.
- **Flavors:** `dev`, `staging`, `prod` with distinct application IDs suffixes and API endpoints; no staging endpoints in the prod artifact.

## 31.2 Design System (GAP-030)

- Token set: color (light/dark/high contrast), typography scale (supports system font scaling up to 200%), spacing, shape, elevation, motion.
- Components: buttons, inputs with validation states, status chips tied to state-machine enums, bottom sheets, offline banner, sync indicator, map card, empty/error/loading templates.
- Status chips MUST map 1:1 to Part I state-machine states so UI vocabulary matches API vocabulary.
- Driver ergonomics: large touch targets (≥48dp, ≥56dp for primary in-vehicle actions), one-handed reach, glanceable layouts for use at stops; **no data entry while moving** is enforced by design for active-trip screens.

## 31.3 Navigation and Deep Links (GAP-022)

| Graph | Start | Notes |
|---|---|---|
| `auth` | Sign-in | OIDC, MFA, recovery, biometric unlock |
| `workspace` | Workspace/context resolver (SH-GEN-001) | Forces explicit organization selection when multiple; clears caches on switch |
| `driver` | DR-001 | Bottom nav: Home, Jobs, Earnings, Messages, Profile |
| `jobExecution` | DR-005 → DR-006 → DR-007 → DR-008 → DR-009/DR-010 | Linear flow that survives process death via saved state + Room |
| `settings` | Account, notifications, language, privacy, subscription | |

- Deep links (verified App Links): `/jobs/{id}`, `/assignments/{id}/offer`, `/shipments/{id}`, `/documents/{id}`. Every deep link **re-authorizes server-side**; a link to a resource the user cannot access shows a safe denied state (matches SH-GEN-002 acceptance).
- Notification taps route through the same links.
- Back-stack rules: an active job flow cannot be popped by accident; exit requires explicit pause or completion.

## 31.4 State Management (GAP-023)

- `UiState` is immutable and fully describes a screen: `Loading`, `Content`, `Empty`, `Error(retryable)`, `Offline(stale)`.
- One-off effects (navigation, snackbars) via `SharedFlow`/channels, not state.
- Every mutation returns a typed result (`Success`, `Queued`, `Conflict(code)`, `Failure`). `Queued` is a first-class, user-visible outcome (DR-013).
- Process-death safe: in-progress form data in `SavedStateHandle` and Room drafts; POD drafts persist until submitted.

## 31.5 Local Data and Offline Behavior (extends Section 13)

Room (encrypted via SQLCipher-class solution or equivalent audited approach; key in Android Keystore) holds:

| Local table | Purpose |
|---|---|
| `cached_assignment`, `cached_job`, `cached_shipment_view` | Read cache, with `fetched_at` and `server_version` |
| `cached_contact` | Only approved recipient/pickup contacts, purged on job completion + retention window |
| `pending_operation` | Operation envelope per 13.2: `client_operation_id` PK, type, aggregate, payload JSON, `created_at`, status (`PENDING`, `UPLOADING`, `ACKED`, `CONFLICT`, `FAILED`), attempt count, `depends_on` |
| `pending_evidence` | File URI, checksum, size, upload session, bytes uploaded (resumable) |
| `tracking_buffer` | Batched location points awaiting upload |
| `sync_state` | Cursors, last successful sync |

Rules:
1. UI shows **confirmed** state only after server acknowledgement (13.3); locally queued actions display as "Saved, waiting to sync."
2. Cache TTLs per resource; stale data is labeled, never silently presented as current.
3. Local data is wiped on sign-out, on account deletion, and when authorization is revoked (`AUTHORIZATION_REVOKED`).
4. Room migrations are tested on every schema bump with exported schemas; destructive migration is **forbidden** for tables holding `pending_operation` or `pending_evidence` because it would lose driver work.
5. Storage pressure: evidence compressed on capture; oldest synced evidence purged first; unsynced items never auto-purged without explicit user action and a warning.

## 31.6 Sync Engine (GAP-025)

- **Triggers:** connectivity regained, app foreground, push hint, periodic WorkManager (battery-aware), manual "Sync now" in DR-013.
- **Ordering:** per-aggregate FIFO honoring `depends_on`; independent aggregates may sync in parallel with a small concurrency cap.
- **Backoff:** exponential with jitter; cap; permanent errors (validation, conflict) stop retry and surface to the user.
- **Request:** batches to `POST /sync/operations`; response is per-operation: `ACKED`, `DUPLICATE_OPERATION` (treated as success with original outcome), or a conflict code from 13.4.
- **Conflict UX:** each category maps to a defined screen/action. Example: `ASSIGNMENT_NO_LONGER_ACTIVE` → clear explanatory state, local draft preserved read-only, one-tap "Contact dispatcher"; `REQUIRES_MANUAL_REVIEW` → shows case reference.
- **Evidence upload:** resumable chunked upload via pre-signed session, checksum validated; POD operation is only submitted after required evidence uploads reach `COMPLETE`, or is submitted referencing pending evidence with server state `DOCUMENT_UPLOAD_INCOMPLETE` handled per 13.4.
- **Clock handling:** `client_recorded_at` is advisory; server uses `received_at` for authority and flags large clock skew.
- **Observability:** local counters (queue depth, oldest pending age) reported with consent-aware telemetry.

## 31.7 Location, Tracking, and Maps (GAP-026, GAP-034; ADR-010, ADR-012)

- **Permission flow:** in-app prominent disclosure *before* the OS prompt explaining what is collected, when, why, and who sees it; request foreground location first, then background location **only if** the final design needs it, with a separate justification (see 34.3). Prefer a **foreground service** with persistent notification during an active trip, which avoids background-location permission in most designs.
- **Collection:** fused location provider; adaptive sampling (speed/battery/state); points buffered in `tracking_buffer` and uploaded in batches to `/tracking/events`.
- **Windows:** tracking only during authorized operational windows (online + active assignment), per ADR-010; stops immediately on job completion or driver going offline.
- **Driver controls:** visible tracking state, clear off switch for non-working time.
- **Maps:** MapLibre with provider adapter; offline tile caching governed by provider license; navigation hand-off to external navigation apps via intents is the default, with in-app guidance only where the licensed provider allows.
- **Battery/data safeguards:** batching, doze-friendly scheduling, low-power mode behavior documented and tested.

## 31.8 Capture Components (GAP-027)

- **Camera/evidence:** CameraX; EXIF handling policy (strip unneeded metadata, keep time and location if consented and required); on-device compression within quality limits; checksum before upload.
- **Signature capture:** Compose canvas → bitmap; stored as evidence with timestamp.
- **Barcode/QR scan:** ML Kit-class scanner for parcel and OTP QR flows.
- **Recipient OTP:** entry UI with attempt limits; OTP validated server-side only (OQ-010 policy-configurable).
- **Photo guidance:** overlays to reduce unusable evidence; immediate quality hints (blur/dark).

## 31.9 Accessibility and Adaptive UI (GAP-029, GAP-036; NFR-010)

- Target: WCAG 2.2 AA equivalents for mobile; TalkBack labels and roles on every actionable element; logical focus order; no information by color alone (status chips also carry text/icon).
- Touch target and contrast minimums enforced by automated checks (Compose accessibility tests, lint) plus manual TalkBack audit per release.
- Dynamic type: layouts tested at 200% font scale; no truncation of critical actions.
- Reduced motion respect; captions/alternatives for any media.
- Adaptive layouts using window size classes for tablets and foldables; critical flows verified in portrait/landscape.

## 31.10 Localization and RTL (GAP-028; NFR-009, OQ-008)

- All strings externalized; no concatenated sentences; ICU plural/gender rules; per-app-language support via Android per-app locale APIs.
- **Launch set (proposed, Pending OQ-008):** English + launch-market languages, with **Arabic (RTL) treated as a first-class locale from day one**, not retrofitted.
- RTL: use `start/end` rather than `left/right`; mirror directional icons; test bidirectional text (Arabic with embedded Latin numbers/IDs); numerals per locale with option to force Western digits for IDs and OTPs.
- Formatting: dates, times, numbers, currency via locale APIs; **timezone shown explicitly** on schedule windows; time stored UTC.
- Pseudo-localization build in CI to catch truncation and hard-coded strings; layouts tested with long German-style expansion and RTL.
- Server error codes map to localized client messages; server never sends user-facing prose as the only error content.
- Process: source catalog in `packages/localization`, translation memory/glossary, translator context screenshots, string freeze before release.

## 31.11 Performance Budgets (GAP-031)

| Metric | Budget (initial, to be tuned on target devices) |
|---|---|
| Cold start to interactive (mid-range device) | ≤ 2.5 s |
| Warm start | ≤ 1.0 s |
| Frame rendering | < 1% janky frames on primary flows |
| Memory (active trip) | Stay within device-class budget; no unbounded caches |
| APK/AAB download size | Track per release; budget set at baseline, regressions flagged |
| Background battery (active trip, 8 h) | Measured, with a target set after device lab baseline |
| ANR rate / crash-free | Tracked against Play vitals thresholds (Section 34.7) |

Techniques: Baseline Profiles and Startup Profiles; lazy lists with stable keys; avoid recomposition hot spots; image downsampling; R8 full mode; deferred initialization; Macrobenchmark tests in CI for startup and scrolling on a reference device.

## 31.12 Client Security (extends 14.3)

- Keystore-backed secrets; biometric app lock (GAP-035) with fallback to device credential; configurable inactivity timeout.
- Screenshots/screen recording blocked on sensitive screens (payout details, documents) via secure flag.
- Root/emulator/tamper signals feed Play Integrity requests; policy decides degrade vs block, never silently trusting the client.
- Certificate pinning with a rotation plan; debug-only proxy exceptions limited to non-prod flavors.
- No sensitive data in logs, clipboard, or backups: `allowBackup` policy decided explicitly, with data extraction rules excluding the encrypted DB and tokens.
- Crash/ANR reporting (GAP-032) with PII scrubbing; diagnostics export for support is user-initiated.

## 31.13 In-App Update and Version Control (GAP-033)

- Flexible in-app update prompts for recommended updates; immediate update flow for enforced minimum versions from remote config.
- When the server returns `426`, the app shows a non-dismissable update screen but still allows **sync of already-queued operations** where the API version permits, so no driver work is lost.

## 31.14 Subscription UI (new module `feature/subscription`)

- Plan comparison, current plan, entitlement limits, upgrade/downgrade, manage-subscription deep link to Play, restore purchases.
- Prices come from Play product details (store-localized), never hard-coded.
- Clear disclosure of billing terms before purchase; no dark patterns; cancellation guidance shown.
- Drivers employed by a subscribed organization never see purchase prompts; only org owners/admins do.

## 31.15 Front-end Acceptance Matrix (additions to 19.2)

| ID | Criterion | Verification |
|---|---|---|
| FE-AC-01 | Every DR screen implements all states: loading, content, empty, error, offline-stale | UI tests per screen |
| FE-AC-02 | Airplane-mode flow: accept → pickup → POD completes locally and syncs once connectivity returns, zero duplicates | Instrumented offline test |
| FE-AC-03 | Process death mid-POD restores the draft | Instrumented test |
| FE-AC-04 | RTL: all primary flows pass visual and functional checks in Arabic | Screenshot tests + manual QA |
| FE-AC-05 | TalkBack completes the job-execution flow | Manual audit |
| FE-AC-06 | Workspace switch clears prior org data | Integration test |
| FE-AC-07 | Revoked authorization wipes local operational data | Integration test |
| FE-AC-08 | Entitlement change reflected within one refresh cycle; server still enforces | Integration test |

---

# 32. Database Block (DB)

## 32.1 Principles

PostgreSQL + PostGIS as system of record. Part I's schema (Section 8) is **preserved unchanged**. Part II adds tables, indexes, partitions, and policies by additive migrations only. Naming: `snake_case`, UUIDv7 (time-ordered) primary keys for new tables, `created_at/updated_at timestamptz`, soft-delete only where retention policy requires it.

## 32.2 Conventions

| Topic | Rule |
|---|---|
| Money | `numeric(19,4)` + `currency_code char(3)`; never float |
| Time | `timestamptz` UTC; local timezone stored separately where schedules need it |
| Enums | Lookup tables or constrained text with check constraints (easier to evolve than native enums) |
| Tenant | `tenant_id uuid not null` on every tenant-owned table; composite FKs include tenant where feasible |
| JSON | `jsonb` only for genuinely schemaless payloads (checklists, rule bodies); anything queried by key gets columns or a GIN/expression index |
| Spatial | `geography(Point,4326)` for points, `geometry`/`geography` polygons for coverage; GiST indexes |
| Audit | Append-only tables protected by revoke of UPDATE/DELETE and triggers raising on mutation |

## 32.3 Normalization and Relationship Review of Part I

Findings from analyzing Section 8 (recorded as proposals, not edits):

| ID | Observation | Proposal |
|---|---|---|
| DBR-001 | `disputes` references order/shipment/payment as three nullable FKs with a "must reference at least one" rule | Add a `CHECK (num_nonnulls(order_id, shipment_id, payment_id) >= 1)` constraint |
| DBR-002 | `provider_profiles` has nullable `organization_id` and `user_id` with "exactly one primary owner" rule | Add `CHECK ((organization_id IS NULL) <> (user_id IS NULL))` |
| DBR-003 | `assignments` must allow at most one active assignment per job | Partial unique index `ON assignments(delivery_job_id) WHERE status IN ('RESERVED','ACCEPTED','ACTIVE')` |
| DBR-004 | `invitations`: one pending invite per email per org | Partial unique index on `(organization_id, lower(email)) WHERE status='PENDING'` |
| DBR-005 | `ledger_entries` balance rule | Deferred constraint trigger asserting debit total = credit total per `transaction_group_id` at commit |
| DBR-006 | `idempotency_records` scope | Unique on `(actor_id, operation_scope, key)` with TTL purge |
| DBR-007 | `quotes` immutability once ISSUED | Trigger rejecting UPDATE of price columns when status ≠ DRAFT |
| DBR-008 | `proofs_of_delivery`, `audit_logs` append-only | Revoke UPDATE/DELETE; enforcement trigger |

These are additive constraints; they do not change column definitions that existing code relies on, but they MUST be validated against existing data before enabling (Section 32.8).

## 32.4 New Tables (GAP-037)

| Table | Key columns | Notes |
|---|---|---|
| `subscription_plans` | id, key, tier, period, version, is_active | Versioned catalog |
| `plan_prices` | plan_id, market_code, currency_code, amount, store_product_id | Display/reference; store is charge authority |
| `plan_entitlements` | plan_id, feature_key, limit_value | Feature + numeric limits |
| `subscriptions` | id, tenant_id, plan_id, source, status, started_at, current_period_end, external_ref | One active per tenant (partial unique) |
| `subscription_events` | id, subscription_id, event_type, provider_event_id, payload, received_at | Append-only; unique provider_event_id for idempotency |
| `entitlements` | tenant_id, feature_key, limit_value, source_subscription_id, computed_at | Materialized, recomputable |
| `purchase_tokens` | id, tenant_id, token_hash, product_id, state, acknowledged_at | Hash of token, not raw, plus encrypted raw if required for API calls |
| `devices` | id, user_id, platform, app_version, os_version, registered_at, last_seen_at, revoked_at | |
| `push_tokens` | id, device_id, token_enc, provider, updated_at, invalid_at | |
| `consents` | id, user_id, consent_type, version, granted, recorded_at, source | Append-only |
| `deletion_requests` | id, user_id, status, requested_at, execute_after, completed_at | |
| `data_export_requests` | id, user_id, status, object_key, expires_at | |
| `feature_flags` | key, default_value, description | |
| `feature_flag_rules` | flag_key, scope_type, scope_id, percentage, value | |
| `tenant_quotas` | tenant_id, quota_key, limit_value, period | |
| `tenant_usage` | tenant_id, quota_key, period_start, used | Incremented transactionally or via counters |
| `notification_preferences` | user_id, category, channel, enabled, quiet_start, quiet_end | |
| `notification_deliveries` | id, notification_id, channel, status, attempted_at, error_code | |
| `market_configs` | market_code, currencies, languages, tax_profile_json, feature_overrides, residency_region | Backs Section 2.1 |
| `retention_policies` | data_class, retention_period, legal_basis, action | Drives purge job |
| `legal_holds` | id, scope_type, scope_id, reason, created_at, released_at | Overrides purge |

## 32.5 Index Catalog (GAP-039)

| Table | Index | Purpose |
|---|---|---|
| all tenant tables | `(tenant_id, id)` and `(tenant_id, status, created_at DESC)` | Tenant-scoped lists |
| `orders` | `(customer_profile_id, created_at DESC)`, `(provider_profile_id, status)` | Order lists |
| `quotes` | `(order_id, version DESC)`, `(valid_until) WHERE status='ISSUED'` | Latest quote, expiry job |
| `shipments` | `(tenant_id, status, updated_at DESC)`, `(order_id)` | Dashboards |
| `delivery_jobs` | `(tenant_id, status, scheduled_window)` | Unassigned queue |
| `assignments` | partial unique (DBR-003), `(driver_id, status)` | One active per job; driver's work |
| `driver_availability` | GiST/exclusion on `(driver_id, tstzrange(starts_at, ends_at))` | No overlap |
| `tracking_events` | BRIN on `recorded_at`, `(shipment_id, recorded_at DESC)`, GiST on `geo_point` | Time-series and spatial |
| `service_coverage_areas` | GiST on `area_geometry` | Coverage matching |
| `documents` | `(owner_context, status)`, `(checksum)` | Lookups, dedupe |
| `outbox_events` | `(published_at) WHERE published_at IS NULL` | Relay scan |
| `audit_logs` | `(tenant_id, occurred_at DESC)`, `(resource_type, resource_id)` | Audit queries |
| `ledger_entries` | `(account_id, posted_at)`, `(transaction_group_id)` | Reconciliation |
| `subscriptions` | `(tenant_id) WHERE status IN ('TRIAL','ACTIVE','GRACE')` unique | One active |
| `idempotency_records` | unique `(actor_id, operation_scope, key)`, `(expires_at)` | Replay, purge |
| `devices` | `(user_id)`, `(last_seen_at)` | Device lists |

Rule: every index is justified by a documented query; unused indexes are reviewed quarterly (statistics-based). New indexes on large tables use `CREATE INDEX CONCURRENTLY`.

## 32.6 Android Local Schema (Room) Alignment

Local tables (31.5) are projections of server resources with `server_version`/`etag`. Local primary keys are the server UUIDs (so deep links and sync align); `pending_operation.client_operation_id` is the only client-generated key and equals the idempotency key sent to the server. Room schema JSON is exported and checked into the repo; each migration has a test.

## 32.7 Partitioning and Growth (GAP-038)

| Table | Strategy | Retention link |
|---|---|---|
| `tracking_events` | Range partition by month (consider weekly at high volume); detach and archive old partitions | Location retention (OQ-009) |
| `audit_logs` | Range partition by month | Legal/audit retention |
| `outbox_events` | Range partition by day; drop published partitions after a safe window | Ops |
| `notification_deliveries` | Monthly partitions | Short |
| `idempotency_records` | Periodic delete or day partitions | TTL |

Partition creation is automated by a job and monitored; a missing future partition is a paging alert.

## 32.8 Migration Policy (GAP-040)

1. **Expand → migrate → contract.** Additive change first; backfill in batches; switch reads; only then remove old structures in a later release.
2. **Backward compatibility:** the previous API version and the previous Android release MUST continue to work against the migrated schema.
3. Every migration has an up script, a documented rollback (or a stated roll-forward-only reason), and a dry run on a production-sized masked copy with timing.
4. No long locks on hot tables: use `NOT VALID` constraints then `VALIDATE`, `CONCURRENTLY` indexes, batched backfills.
5. Constraints from 32.3 are enabled in two steps: detect violating rows, remediate, then validate.
6. Migrations run in CI against an ephemeral database; schema drift detection compares migration-built schema to the expected snapshot.
7. Destructive operations require an ADR and a verified backup point.

## 32.9 Backup, Restore, and DR (GAP-041)

| Item | Specification |
|---|---|
| Method | Continuous WAL archiving with PITR + daily base backups |
| Targets (planning) | RPO ≤ 15 min, RTO ≤ 4 h (Shared SaaS); to be confirmed by exercise (NFR-008) |
| Storage | Separate account/region from primary; immutable/versioned |
| Object storage | Versioning + cross-region replication; lifecycle rules |
| Restore testing | Automated weekly restore to an isolated instance with integrity checks; quarterly full DR game day; results logged |
| Redis | Treated as ephemeral; rebuildable from DB |
| Evidence | Backups are only considered valid after a recorded successful restore |

## 32.10 Encryption (GAP-042)

- In transit: TLS everywhere, including DB connections.
- At rest: storage-level encryption (KMS) for DB volumes, backups, and object storage.
- Field-level (envelope) encryption for high-sensitivity columns: payout account details, identity document numbers, push tokens, purchase tokens (where stored raw).
- Key hierarchy: KMS master → per-tenant or per-data-class data keys → field encryption; rotation procedure tested.
- Searchable encrypted fields use blind indexes (HMAC) instead of decrypting at query time.

## 32.11 Data Retention and Privacy (GAP-043; OQ-009)

| Data class | Proposed retention (to be set by Legal/Privacy per market) | End action |
|---|---|---|
| Live location points | Minimum required (e.g., tens of days) then aggregate | Delete raw, keep derived route summary |
| Shipment/order records | Per commercial/tax law | Archive then delete |
| Ledger, invoices, settlements | Statutory financial retention | Retain, restrict access |
| POD evidence | Dispute window + legal policy | Archive then delete |
| Audit logs | Security/legal policy | Archive |
| Identity documents | Verification validity + policy | Delete or encrypt-archive |
| Messages | Support/dispute window | Delete |
| Telemetry/analytics | Short, aggregated | Delete |
| Deleted-account personal data | After grace period | Delete/anonymize except retained legal records |

Mechanics: `retention_policies` drive a purge job; `legal_holds` suppress purge; purge actions are logged; anonymization is irreversible; backups age out on their own schedule and the deletion notice states this.

## 32.12 Scalability Plan (GAP-044)

| Stage | Trigger (indicative) | Action |
|---|---|---|
| 1 | Baseline | Single primary + HA standby + PITR; PgBouncer |
| 2 | Read-heavy dashboards degrade | Read replicas for reporting and tracking reads; routing in data layer |
| 3 | `tracking_events` dominates storage/IO | Move to dedicated time-series store or separate cluster; keep latest position in Redis/materialized table |
| 4 | Single-tenant hot spots | Tenant sharding or dedicated data plane (aligns with Dedicated Cloud) |
| 5 | Multi-region demand | Regional clusters per data-residency market |

Capacity inputs (15.1) MUST be filled before stage decisions; thresholds above are examples, not commitments.

## 32.13 Database Acceptance (additions to 19.3/19.5)

| ID | Criterion | Verification |
|---|---|---|
| DB-AC-01 | RLS blocks cross-tenant reads for all tenant tables under the app role | Automated security suite (NFR-005) |
| DB-AC-02 | Concurrent assignment attempts yield exactly one active assignment | Concurrency integration test (SO-008) |
| DB-AC-03 | Unbalanced ledger group cannot commit | DB test |
| DB-AC-04 | Append-only tables reject UPDATE/DELETE | DB test |
| DB-AC-05 | Every migration passes up, rollback/roll-forward, and previous-app-version compatibility | CI |
| DB-AC-06 | Restore test meets recorded RPO/RTO | DR exercise log |
| DB-AC-07 | Purge job honors legal holds | Integration test |

---

# 33. Phased Roadmap

## 33.1 Phase Structure and Dependency Graph

Phases are ordered by dependency. A phase may start only when its listed prerequisites have passed their verification checklists. Parallel tracks (GP, QA, RL) begin in Phase 0 and are extended in every phase.

```text
PH-0 Decisions & Foundations
   └─> PH-1 Platform Core (BE: identity/tenancy/authz; DB: core schema; FE: skeleton)
         └─> PH-2 Provider & Catalog, Documents, Notifications/Devices
               └─> PH-3 Cargo, Orders, Pricing, Booking  (vertical slice part 1)
                     └─> PH-4 Shipments, Dispatch, Fleet  (vertical slice part 2)
                           └─> PH-5 Driver Android Execution + Offline Sync (vertical slice part 3)
                                 ├─> PH-6 Tracking, Exceptions, POD hardening
                                 └─> PH-7 Finance, Subscriptions & Play Billing
                                       └─> PH-8 Customer & Owner Android modules, Web parity
                                             └─> PH-9 Governance, Scale, Enterprise
                                                   └─> PH-10 Hardening, Compliance Closure, Launch
```

PH-6 and PH-7 may run in parallel after PH-5. Every phase's exit also requires the GP/QA/RL tracks' phase increments (33.12).

## 33.2 PH-0 — Decisions and Foundations

| Item | Detail |
|---|---|
| Objective | Clear Section 24 readiness items; establish repository, environments, pipelines, and baseline policies so Phase 1 can write code safely |
| Prerequisites | None |
| Deliverables | ADR-001..014 drafted with recommended resolutions; OQ-001..014 decided or defaulted with owners; launch market chosen; repo scaffold per Section 21; CI skeleton; environment matrix (36.2); Play Console app created in draft; threat model v1; privacy data map v1; permission manifest v1; OpenAPI skeleton |
| Acceptance | Section 24 checklist signed; first-slice plan approved; dev/staging environments reproducible from IaC; CI runs lint, build, and a hello-world contract test |
| Risks and controls | Unresolved legal decisions block scope → proceed with market-configurable defaults and mark dependent features flagged-off; decision latency → time-boxed decision meetings with a default-if-no-answer rule recorded in the ADR |

## 33.3 PH-1 — Platform Core

| Item | Detail |
|---|---|
| Objective | Identity, sessions, organizations, membership, RBAC/ABAC, workspace resolver, audit, outbox, idempotency |
| Prerequisites | PH-0 |
| BE | Epics 001–004; auth with OIDC/PKCE, refresh rotation; permission manifest seeding; tenant context enforcement; outbox relay; idempotency middleware; rate limiting baseline; health endpoints |
| DB | Core schema from Section 8.2 (identity/tenancy), RLS policies, audit/outbox/idempotency tables, DBR constraints enabled where applicable |
| FE | Android skeleton: modules (31.1), design system v0, auth flow, workspace resolver (SH-GEN-001), navigation shell, encrypted DB scaffolding, CI build of signed debug/internal artifact |
| Deliverables | Working sign-in on Android against staging; org creation; invitation; role assignment; audit trail visible; contract tests green |
| Acceptance | Matrix test: every role × endpoint matches Section 7.3; cross-tenant suite passes (NFR-005); token reuse detection proven; workspace switch clears cache (FE-AC-06) |
| Risks and controls | Auth provider lock-in → adapter boundary; RLS performance → benchmark with realistic row counts; scope creep → traceability matrix gate |

## 33.4 PH-2 — Provider, Catalog, Documents, Devices, Notifications

| Item | Detail |
|---|---|
| Objective | Providers and services exist and are verified; documents flow securely; devices and notifications work |
| Prerequisites | PH-1 |
| BE | Epics 005–006, 019 (documents, governance basics); provider profiles; verification cases; service catalog and coverage; document upload sessions, malware scan, review; device registry; FCM integration; notification preferences; feature flags and remote config |
| DB | Provider/marketplace tables, documents, verification, devices, push_tokens, notification tables, feature flags, market_configs |
| FE | Driver profile and documents (DR-002), notification center (SH-GEN-003), document center (SH-GEN-004), push handling, remote-config client, forced-update screen |
| Acceptance | Document cannot be downloaded before scan passes; unverified org cannot publish restricted service (SO-002); push arrives on a physical device and a tap deep-links with re-authorization; min-version gate returns 426 and app shows update screen |
| Risks | Push unreliability on OEM battery managers → polling fallback and OEM guidance; document PII exposure → pre-signed short URLs and access logging |

## 33.5 PH-3 — Cargo, Orders, Pricing, Booking

| Item | Detail |
|---|---|
| Objective | Customer can request, receive a quote, accept, and book (vertical slice steps 1–3) |
| Prerequisites | PH-2 |
| BE | Epics 007–010; cargo taxonomy and eligibility engine with versioned rules (ADR-011); pricing rules and immutable quote snapshots; order and quote state machines; booking with idempotent acceptance |
| DB | Cargo, orders, quotes, bookings, rule tables, DBR-007 immutability trigger |
| FE | Customer cargo request builder and quotes (CU-005/006/007) in web per Part I; Android customer module scaffold begins (flagged) |
| Acceptance | Order cannot be CONFIRMED without accepted quote (SO-007); accepted quote is an immutable snapshot; double-tap accept yields one booking (NFR-004); eligibility decisions store rule version |
| Risks | Rule complexity → start with small tested rule set and OQ-004 non-regulated cargo only; pricing disputes → snapshot and reasons stored |

## 33.6 PH-4 — Shipments, Dispatch, Fleet

| Item | Detail |
|---|---|
| Objective | Confirmed bookings become shipments and jobs; dispatcher assigns eligible drivers/vehicles safely |
| Prerequisites | PH-3 |
| BE | Epics 011–013; shipment and job lifecycle via domain commands; driver/vehicle registry; qualification and document-based eligibility; candidate evaluation (hard constraints then ranking); atomic reservation; offer expiry job |
| DB | Shipment/execution and fleet tables; DBR-003 partial unique; availability exclusion constraint; indexes in 32.5 |
| FE | Dispatch control center (SO-008) in web; Android owner companion (read-only job queue) optional |
| Acceptance | Concurrent assign → ≤1 active assignment (DB-AC-02); expired mandatory document makes driver ineligible (SO-009); every transition emits an event and audit record |
| Risks | Race conditions → DB constraints plus transactional reservation; fairness/ranking disputes → manual/assisted dispatch only at launch (ADR-008) |

## 33.6a PH-5 — Driver Android Execution and Offline Sync

| Item | Detail |
|---|---|
| Objective | Complete DR-001..DR-013 on device with offline-first execution; completes vertical slice steps 6–8 |
| Prerequisites | PH-4 |
| BE | Driver execution endpoints; `/sync/operations` with per-operation results; resumable evidence uploads; POD validation; conflict categories; idempotent pickup/POD |
| DB | Pending-operation compatible server tables; POD append-only enforcement |
| FE | All driver screens; Room encrypted DB; sync engine; camera/signature/barcode; location foreground service; offline banner; DR-013; localization incl. Arabic RTL; accessibility pass |
| Acceptance | FE-AC-01..07; airplane-mode end-to-end; replay of every operation returns original outcome; same op ID with different payload → idempotency conflict; kill-app/process-death tests pass |
| Risks | OEM background restrictions → foreground service during active trips, device lab on top OEMs; evidence upload failures → resumable chunks plus retry UX; battery drain → adaptive sampling and measured budget |

## 33.7 PH-6 — Tracking, Exceptions, POD Hardening

| Item | Detail |
|---|---|
| Objective | Reliable tracking and exception handling; customer sees delivered state and evidence |
| Prerequisites | PH-5 |
| BE | Epics 016–017; tracking ingest with validation (speed/jump plausibility), ETA/delay detection; incidents, failed delivery, returns; customer tracking authorization (ADR-010) |
| DB | `tracking_events` partitioning, retention job, latest-position projection |
| FE | DR-010 polish; customer live tracking (web; Android customer module if enabled); privacy indicators |
| Acceptance | Tracking visible only to authorized, time-windowed viewers; failed delivery creates attempt, event, and dispatcher task; location purge honors retention |
| Risks | Privacy complaints → consent ledger and visible tracking state; GPS spoofing → plausibility checks plus integrity verdicts |

## 33.8 PH-7 — Finance, Subscriptions, Play Billing

| Item | Detail |
|---|---|
| Objective | Money flows correct and auditable; SaaS plans purchasable and enforced |
| Prerequisites | PH-5 (parallel with PH-6) |
| BE | Epic 018; payment adapter (one provider per launch market); ledger; invoices; settlements; reconciliation; subscriptions module; Play verification and RTDN; entitlements enforcement; quotas |
| DB | Finance tables with DBR-005; subscription tables; tenant quotas/usage |
| FE | Earnings (DR-011); subscription UI (31.14); billing-state banners |
| Acceptance | Ledger always balanced (DB-AC-03); webhook replay is harmless; Play purchase → entitlement within target latency; refund/revoke removes entitlement; billing lapse never blocks safety features or in-flight deliveries (30.5.3) |
| Risks | Policy misclassification of payments (subscription vs physical-service) → written Play-policy review (OQ-P2-02); webhook ordering → provider event version + idempotency; tax errors → market tax profiles reviewed by qualified finance/legal |

## 33.9 PH-8 — Customer and Owner Android Modules, Web Parity

| Item | Detail |
|---|---|
| Objective | Optional Android modules for Customers (CU-) and Owner/Dispatcher companion (SO- subset); web workspaces reach acceptance |
| Prerequisites | PH-6, PH-7 |
| Deliverables | `feature/customer` and `feature/owner` modules using the same API and shared models; role-based module gating by capability response; web workspace acceptance per 19.2 |
| Acceptance | One APK/AAB serves roles by capability; no role sees another's modules; traceability matrix complete for all new screens |
| Risks | App size growth → dynamic feature modules; role confusion → explicit workspace switcher |

## 33.10 PH-9 — Governance, Scale, Enterprise

| Item | Detail |
|---|---|
| Objective | Admin governance, disputes, policy versioning, enterprise profile, analytics |
| Prerequisites | PH-8 |
| Deliverables | PA-001..005; dispute and refund workflow (J-009); country/policy configuration UI; analytics pipeline (GAP-016); dedicated-cloud deployment profile; MCP ops layer (optional, S3) |
| Acceptance | Policy change is versioned and effective-dated; dispute lifecycle auditable; dedicated deployment reproducible from IaC |
| Risks | Over-building admin → prioritize by support volume |

## 33.11 PH-10 — Hardening, Compliance Closure, Launch

| Item | Detail |
|---|---|
| Objective | Production readiness: security, performance, compliance, operations |
| Prerequisites | PH-7 minimum for commercial launch; PH-8/9 for expanded launch |
| Deliverables | External pen test remediated; load test at target capacity; DR exercise; Play Console package complete and approved (Section 34); closed/open testing completed; staged rollout plan; runbooks and on-call; support readiness; legal documents published |
| Acceptance | All Section 19.6 release gates plus Part II gates (Section 36.8) green |
| Risks | Play review delays → submit early to internal/closed testing and request pre-review of sensitive permissions; late findings → freeze scope and fix-forward with rollback ready |

## 33.12 Cross-phase Track Increments

| Track | Per-phase increment |
|---|---|
| GP | PH-0 Play Console + app record; PH-2 permissions inventory; PH-5 location/camera declarations and disclosures; PH-7 billing configuration; PH-10 full submission |
| QA | Each phase ships its own unit/integration/UI tests; PH-5 adds offline suite; PH-7 adds payment and webhook suites; PH-10 adds load/security/chaos |
| RL | PH-0 pipeline skeleton; PH-1 signed internal builds; PH-4 internal testing track; PH-8 closed testing; PH-10 staged production rollout |

## 33.13 Phase Gate Template (applies to every phase)

Each phase closes with a **Phase Closure Record** containing: (1) verification checklist results, (2) changelog entries, (3) COMPLETE / PENDING / BLOCKED statement, (4) risk register delta, (5) traceability matrix delta, (6) updated decision/ADR status. A phase is not closed if any S1 acceptance criterion is unverified. See Appendix C for the template.

---

# 34. Google Play Compliance Track (GP)

> **Verification note:** Google Play policies, Data safety fields, and target API requirements change over time. The items below define *what must be satisfied and evidenced*; exact current thresholds and form fields MUST be re-verified against Play Console and official policy pages at each submission. Part II deliberately avoids stating a specific target API number as current fact.

## 34.1 Compliance Matrix

| ID | Area | Requirement | Evidence artifact | Phase |
|---|---|---|---|---|
| GP-01 | Target API level | App targets the API level Play requires for new apps/updates at submission time; compileSdk/targetSdk aligned; behavior changes for each new target level tested | Build config, test report | PH-0 and each release |
| GP-02 | App signing | Play App Signing enabled; upload key protected; key loss runbook | Console screenshot, runbook | PH-0 |
| GP-03 | Bundle format | Android App Bundle for upload; size within limits; dynamic features where used | CI artifact | PH-1 |
| GP-04 | Privacy policy | Public, accessible URL, linked in Console and in-app; matches actual data practices | Published policy, change log | PH-2 onward |
| GP-05 | Data safety form | Declares all data collected/shared, purposes, encryption, deletion; matches SDK behavior and server practices | Completed form + data map | PH-5, re-check each release |
| GP-06 | Account deletion | In-app path and web path to request deletion; data deleted/retained disclosed | Screens, web page | PH-2 (spec) / PH-10 (final) |
| GP-07 | Permissions | Only permissions needed; each justified; runtime prompts with rationale | Permission inventory (34.3) | PH-2 onward |
| GP-08 | Location policy | Prominent in-app disclosure; background location only if essential and declared; foreground-service type declared; demo video if requested | Disclosure screen, declaration, video | PH-5 |
| GP-09 | Foreground service | Correct service type, user-visible notification, permitted use | Manifest, declaration | PH-5 |
| GP-10 | Billing policy | Digital subscriptions via Play Billing; clear terms; cancellation; restore; no steering violations; physical-service payments handled per policy | Billing review memo (OQ-P2-02) | PH-7 |
| GP-11 | User-generated content / messaging | Reporting/blocking, moderation policy for messages | Policy + UI | PH-5/PH-9 |
| GP-12 | Content rating | IARC questionnaire completed accurately | Rating certificate | PH-10 |
| GP-13 | Target audience | Not directed to children; declared accordingly | Console | PH-0 |
| GP-14 | Ads/Families | No ads SDK without disclosure; Families policy N/A | SDK inventory | ongoing |
| GP-15 | Security | HTTPS only; no insecure code loading; no sensitive data in cleartext; Play Integrity use disclosed | Pen test, lint | PH-10 |
| GP-16 | Store listing | Accurate title/description/screenshots, no misleading claims, localized | Listing assets | PH-10 |
| GP-17 | App content declarations | Government/financial/health declarations as applicable; financial features declaration | Console | PH-7/PH-10 |
| GP-18 | Developer verification | Developer account verification and organization details current | Console | PH-0 |
| GP-19 | Pre-launch report | Review Play pre-launch report findings (crashes, accessibility, security) | Report review log | each test build |
| GP-20 | Policy change monitoring | Owner assigned to monitor Play policy updates; quarterly review | Review log | continuous |

## 34.2 Privacy Policy and Legal Documents

Required published documents: Privacy Policy, Terms of Service, Subscription Terms, Location and Tracking Notice, Data Retention and Deletion Notice, Cookie/Tracking notice for web surfaces, and a Security contact page. Each is versioned; the app records acceptance in `consents`; material changes require re-consent where law requires. Content must be reviewed by qualified legal counsel for each launch market.

## 34.3 Permission Inventory (GAP-026)

| Permission | Why | Prompt timing | Fallback if denied |
|---|---|---|---|
| `INTERNET`, `ACCESS_NETWORK_STATE` | API and sync | Install-time | n/a |
| `POST_NOTIFICATIONS` | Assignment offers, alerts | After value is explained, not at first launch | In-app polling; offers visible in Jobs list |
| `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` | Navigation, tracking during active trips | In context at first active trip | Manual status updates (if policy allows) |
| `ACCESS_BACKGROUND_LOCATION` | Only if required by final tracking design | Separate, justified step | Prefer foreground service design to avoid it |
| `FOREGROUND_SERVICE` + location type | Active-trip tracking | At trip start | Tracking disabled with explanation |
| `CAMERA` | Pickup/POD evidence, barcode scan | At first capture | Gallery selection only if policy allows |
| `USE_BIOMETRIC` | App lock | Opt-in | Device credential |
| `RECEIVE_BOOT_COMPLETED` | Only if sync scheduling requires | n/a | Avoid if unnecessary |
| Storage | Avoid broad storage; use scoped storage/photo picker | n/a | n/a |

Any permission not in this table MUST NOT be added without updating this inventory, the Data safety form, and the privacy policy.

## 34.4 Billing Policy Controls (GAP-002)

- Digital subscription features purchased in-app use Play Billing; purchase tokens verified server-side; purchases acknowledged on time.
- Subscription terms (price, period, renewal, cancellation) are shown before purchase; no hidden trials.
- No steering of users to alternative payment methods for digital entitlements in a way the policy prohibits; any web-purchase path is reviewed against current policy and regional exceptions.
- Physical logistics services are real-world services paid via the payment adapter; this classification and any wording in the app MUST be reviewed (OQ-P2-02).
- Refund/revoke events from Play update entitlements via RTDN.

## 34.5 Data Safety Mapping (seed)

| Data type | Collected | Shared | Purpose | Optional | Encrypted in transit | Deletable |
|---|---|---|---|---|---|---|
| Name, email, phone | Yes | With organization/customers per workflow | Account, operations | No | Yes | Yes (subject to retention) |
| Precise location | Yes (active trips) | With dispatcher/customer per ADR-010 | Delivery execution | Required for driver work | Yes | Raw purged per retention |
| Photos/signatures | Yes | With customer/organization | POD | Required for POD | Yes | Per retention |
| Device identifiers (device ID, push token) | Yes | No | Notifications, security | No | Yes | Yes |
| App activity/diagnostics | Yes | Crash/analytics vendors | Stability | Consent-aware | Yes | Yes |
| Financial info (payout details) | Yes | Payment provider | Payouts | Required to be paid | Yes | Per law |
| Purchase history | Yes | Google Play | Entitlements | n/a | Yes | Per law |

The mapping MUST be regenerated from the actual SDK/dependency inventory before each submission; third-party SDK behavior is part of the declaration.

## 34.6 Third-party SDK Governance

Maintain an SDK register (name, purpose, data accessed, version, license, privacy disclosure). New SDKs require security and privacy review. SDKs that collect data not covered by the declaration are rejected.

## 34.7 Play Vitals and Quality Bars

Monitor crash rate, ANR rate, excessive wakeups, stuck partial wake locks, and excessive background network use against Play's bad-behavior thresholds. Internal release criteria set stricter thresholds than Play's (Section 36.8). Regressions block staged-rollout expansion.

## 34.8 Testing Tracks and Launch Sequence

Internal testing → closed testing (real drivers, pilot organization; also satisfies any tester-requirement for new personal developer accounts) → open testing (optional) → production with staged rollout. Pre-launch report and device-lab results are reviewed at each stage.

---

# 35. Testing Track (QA)

## 35.1 Test Pyramid and Ownership

| Layer | Scope | Tooling (candidates) | Gate |
|---|---|---|---|
| Unit | Domain logic, mappers, reducers, rule engines, money math | JUnit, MockK, Turbine / Jest | Coverage target per module (e.g., domain ≥ 80%); critical logic 100% branch for state machines |
| Integration (BE) | Module + real PostgreSQL/PostGIS, Redis, queue in containers | Testcontainers | All S1 flows |
| Contract | OpenAPI conformance; consumer-driven checks for Android client; event schema validation | Spectral, Schemathesis/Pact-style | No breaking changes |
| Android integration | Room, DAOs, migrations, sync engine with fake server | AndroidX Test, Room testing | Migration tests every schema bump |
| UI | Compose UI tests, screenshot tests (including RTL, dark, font scale 200%) | Compose test, Paparazzi/Roborazzi | FE-AC-01..08 |
| E2E | Vertical slice across web, API, Android | Appium/Maestro + API driver | Slice 20.3 passes |
| Security | SAST, DAST, dependency/container scan, secret scan, authorization matrix, fuzzing, mobile security review (MASVS-aligned) | CodeQL/Semgrep, OWASP ZAP, Trivy, gitleaks | No open High/Critical |
| Load/performance | API, sync, tracking ingest, dispatch concurrency | k6/Gatling | NFR-002/003 at target |
| Resilience/chaos | Dependency failure, DB failover, queue stall, network flapping | Toxiproxy-style injection | Recovery without data loss |
| Device lab | Top OEM/OS/API-level matrix incl. low-RAM devices | Firebase Test Lab / physical lab | No P1 on target matrix |
| Accessibility | Automated + manual TalkBack | Accessibility Test Framework | NFR-010 |
| Localization | Pseudo-loc, RTL, long strings, formatting | Custom CI + manual | NFR-009 |
| UAT | Pilot with real operators and drivers | Closed testing track | Sign-off |

## 35.2 Critical Scenario Suite (extends Section 18.2)

| ID | Scenario | Expected |
|---|---|---|
| QA-S-01 | Double-submit quote accept (retry, double tap, two devices) | One booking, one payment intent |
| QA-S-02 | Two dispatchers assign same job simultaneously | One active assignment |
| QA-S-03 | Driver goes offline after accept; completes pickup and POD offline; reconnects | Single ordered replay, final state correct, no duplicates |
| QA-S-04 | Offline operation conflicts with reassigned job | `ASSIGNMENT_NO_LONGER_ACTIVE`, draft preserved, dispatcher notified |
| QA-S-05 | Same `client_operation_id`, different payload | Idempotency conflict, no state change |
| QA-S-06 | Evidence upload interrupted at 60% | Resumes, checksum verified |
| QA-S-07 | Access token expired during sync | Refresh then continue; no duplicate submission |
| QA-S-08 | Refresh token reuse | Session family revoked, user signed out |
| QA-S-09 | User removed from org while app offline | On sync, `AUTHORIZATION_REVOKED`, local data wiped |
| QA-S-10 | Cross-tenant ID guessing on every endpoint | 404/403, no leakage |
| QA-S-11 | Payment webhook replay, out-of-order, forged signature | Idempotent, tolerated, rejected respectively |
| QA-S-12 | Play purchase token reused across orgs | Rejected |
| QA-S-13 | Subscription lapses mid-delivery | Delivery completes; safety features available; gated features restrict afterwards |
| QA-S-14 | Server returns 426 | Update screen shown, queued work still syncs where allowed |
| QA-S-15 | Clock skew on device | Server timestamps authoritative; skew flagged |
| QA-S-16 | Location permission denied or revoked mid-trip | Clear state, manual fallback, no crash |
| QA-S-17 | Process death during POD capture | Draft restored |
| QA-S-18 | Arabic locale full job flow | Layout mirrored, numerals/IDs correct, no clipped actions |
| QA-S-19 | Account deletion with open dispute and unsettled payout | Deletion deferred or partial per policy, user informed |
| QA-S-20 | DB failover during assignment creation | No double assignment; client retry safe |

## 35.3 Load and Capacity Testing (NFR-002/003/007; Section 15.1)

- **Models:** workload profiles from filled capacity inputs (concurrent drivers, tracking events/s, dispatch ops/min, uploads/hour).
- **Tests:** baseline, peak (2×), spike, soak (≥ 12 h), failover under load.
- **Pass criteria:** p95 < 500 ms for common APIs (excluding external providers), 5xx < 1%, outbox lag within SLO, no connection pool exhaustion, no memory growth trend, tracking ingest backlog drains.
- **Output:** capacity report with headroom and scaling recommendations feeding Section 32.12.

## 35.4 Security Testing Plan

| Test | Frequency | Pass |
|---|---|---|
| SAST/dependency/secret/container scan | Every PR | No new High/Critical |
| Authorization matrix and tenant-isolation suite | Every PR | 100% |
| DAST on staging | Weekly and pre-release | No High/Critical |
| Mobile security review (storage, pinning, tamper, intents, deep links, WebViews) | Each major release | MASVS-aligned checklist complete |
| Fuzzing of parsers (uploads, sync envelope) | Pre-release | No crashes |
| External penetration test | Pre-launch and annually / after major change | Critical/High remediated and retested |
| Threat model refresh | Each phase touching trust boundaries | Updated, reviewed |
| Backup/restore and key-rotation drills | Per schedule | Recorded success |

## 35.5 Test Data and Environments

Synthetic, seeded datasets per market (including Arabic names/addresses, multi-branch orgs, multi-role users); no production PII in lower environments; deterministic seeds for reproducible E2E; payment and Play Billing tested with sandbox/test accounts and license testers.

## 35.6 Defect Management and Exit Criteria

Severity definitions (S1 blocker … S4 cosmetic), SLAs for fix, and a release rule: **no open S1/S2 defects** at a release gate; S3 requires an owner and a date. Flaky tests are quarantined with an expiry and never ignored silently.

---

# 36. Release Track (RL)

## 36.1 Branching and Versioning

- Trunk-based development with short-lived branches; protected main; required reviews and green checks.
- **Backend:** semantic versioning per release; API major in URL.
- **Android:** `versionName` = SemVer (`MAJOR.MINOR.PATCH`); `versionCode` monotonically increasing integer generated by CI (never reused); build metadata tied to commit SHA.
- **Database:** migration IDs strictly ordered; release notes list schema changes.
- **Compatibility matrix:** each backend release declares the minimum supported Android versionCode; each Android release declares the API range it supports.

## 36.2 Environment Matrix (GAP-048)

| Env | Purpose | Data | Android flavor | Play track |
|---|---|---|---|---|
| dev | Developer integration | Synthetic | dev | n/a |
| staging | Pre-production verification, load/security tests | Synthetic, production-like volume | staging | Internal testing |
| prod | Live | Real | prod | Closed → Production |

A configuration reference (no secrets) lists every variable, type, default, and owning team (Section 21 requirement).

## 36.3 CI Pipeline (GitHub Actions or equivalent)

1. Lint, format, static analysis (Kotlin: ktlint/detekt; TS: eslint).
2. Unit tests; build; SBOM generation.
3. Security scans (SAST, dependencies, secrets, container).
4. Contract checks and OpenAPI breaking-change diff.
5. Integration tests with ephemeral services; migration dry run.
6. Android: assemble release AAB, lint, R8 mapping upload, Baseline Profile build, Macrobenchmark on reference device (nightly), screenshot tests.
7. Artifact signing (upload key via secure signing step); provenance attestation.
8. Deploy to staging automatically on main; smoke and E2E tests.

## 36.4 CD and Rollout Strategy

**Backend:** blue/green or canary with automated health-based promotion; database migrations follow expand/contract so rollback of code does not require rollback of schema; feature flags decouple deploy from release.

**Android (Play):**

| Stage | Audience | Hold criteria to advance |
|---|---|---|
| Internal testing | Team | Smoke green |
| Closed testing | Pilot orgs/drivers | UAT sign-off, vitals within thresholds |
| Production staged rollout | 1% → 5% → 20% → 50% → 100% | At each step: crash-free ≥ target, ANR below threshold, sync failure and POD failure rates normal, no S1 reports; minimum soak time per step |
| Halt | Any breach | Halt rollout in Play Console, flag/kill-switch, hotfix |

## 36.5 Rollback and Recovery

| Layer | Rollback mechanism |
|---|---|
| Backend code | Redeploy previous image (seconds–minutes) |
| Feature | Kill switch via flag |
| Database | Roll-forward preferred; documented rollback only for reversible migrations; PITR for data corruption with decision authority defined |
| Android | Play cannot force-downgrade installed apps: mitigate by **halting rollout**, shipping a higher-`versionCode` hotfix, server-side flags to disable the faulty path, and server compatibility with previous app versions |
| Config | Versioned remote config with instant revert |

Design implication: because Android rollback is forward-only, **server changes MUST remain compatible with the N−2 Android releases** until the minimum-version gate is raised.

## 36.6 Forced Update Policy

Minimum supported version stored in remote config and server middleware (30.2/31.13). Raising it requires a documented reason (security, breaking contract), advance in-app notice, and confirmation that adoption of the replacement exceeds a defined threshold, except for critical security issues.

## 36.7 Release Calendar and Change Control

Regular release train (e.g., biweekly), freeze windows around peak operational periods for launch markets, emergency hotfix path with expedited but still gated checks, and a Change Advisory record for S1-risk changes.

## 36.8 Part II Release Gates (additive to Section 19.6)

| Gate | Requirement |
|---|---|
| RG-01 | All S1 gaps (GAP register) closed or formally waived with owner/date |
| RG-02 | Traceability matrix complete for released features |
| RG-03 | Zero open High/Critical security findings; pen test retest passed |
| RG-04 | Load test at agreed capacity passed; SLO dashboards live |
| RG-05 | Restore and DR drill recorded within the last quarter |
| RG-06 | Play Console package approved: Data safety, permissions, billing, content rating, privacy policy, deletion path |
| RG-07 | Crash-free sessions and ANR within internal thresholds on closed testing |
| RG-08 | Offline suite (QA-S-03..09, 17) green on device lab |
| RG-09 | Arabic/RTL and accessibility audits passed |
| RG-10 | Runbooks, on-call rota, and support playbooks exercised in a tabletop |
| RG-11 | Legal documents published and market compliance checklist signed |
| RG-12 | Rollback plan rehearsed for backend and Android hotfix path |

## 36.9 Incident Response (GAP-052)

Severity ladder (SEV1–SEV4), on-call rotation, incident commander role, communication templates (status page, customer notice), blameless postmortem within a set window, and action tracking. Privacy-incident procedure includes regulatory notification timelines per market, owned by Legal/Privacy.

---

# 37. Phase Execution Log and Status Reporting

## 37.1 Honest Execution Statement

This turn executed the **analysis and specification** work that precedes code. The environment contained one uploaded Markdown file and no repository, build system, Play Console, or running services. Therefore:

- No application code was written, modified, or deleted.
- No migrations were run; no tests were executed; no release was performed.
- "Complete" below means *the document deliverable exists and is internally consistent*, not that software is built or verified.

## 37.2 Execution Log

| Step | Activity | Result |
|---|---|---|
| EX-01 | Read and mapped Part I (25 sections) | Done; inventory in Section 27 |
| EX-02 | Reconciled header claims vs. file content | REC-001..005 recorded |
| EX-03 | Gap analysis | 52 gaps registered (Section 28) |
| EX-04 | Unified architecture and traceability | Section 29 |
| EX-05 | Back-end, front-end, database blocks | Sections 30–32 |
| EX-06 | Phased roadmap with gates | Section 33 |
| EX-07 | Play, testing, release tracks | Sections 34–36 |
| EX-08 | Phase 0 execution (clear Section 24 checklist) | **Not executable by Claude alone**: requires stakeholder decisions |

## 37.3 Phase Status Board

| Phase | Document spec | Implementation | Status | Blocked on |
|---|---|---|---|---|
| PH-0 | Complete (33.2) | Not started | **PENDING** | OQ-001..014, ADR-001..014 decisions; repo access |
| PH-1 | Complete (33.3) | Not started | PENDING | PH-0 |
| PH-2 | Complete (33.4) | Not started | PENDING | PH-1 |
| PH-3 | Complete (33.5) | Not started | PENDING | PH-2; OQ-004 |
| PH-4 | Complete (33.6) | Not started | PENDING | PH-3; ADR-008 |
| PH-5 | Complete (33.6a) | Not started | PENDING | PH-4; ADR-010/012 |
| PH-6 | Complete (33.7) | Not started | PENDING | PH-5 |
| PH-7 | Complete (33.8) | Not started | **BLOCKED** (decision) | OQ-005/006, OQ-P2-02, payment provider |
| PH-8 | Complete (33.9) | Not started | PENDING | PH-6, PH-7 |
| PH-9 | Complete (33.10) | Not started | PENDING | PH-8 |
| PH-10 | Complete (33.11) | Not started | PENDING | All above |

## 37.4 Changelog (Part II injection)

| ID | Change | Type |
|---|---|---|
| CHG-001 | Appended Part II (Sections 26–38, Appendices A–D) after Section 25 | Addition |
| CHG-002 | *Proposed, not applied:* correct title block "v1.0" to match revision table | Proposed edit |
| CHG-003 | *Proposed, not applied:* DBR-001..008 database constraints | Proposed (needs data validation) |
| CHG-004 | *Proposed, not applied:* ADR-001 resolution toward one multi-role Android app + web | Proposed (needs approval) |
| CHG-005 | Part I Sections 1–25: **no changes** | Preservation |

## 37.5 New Open Questions Raised by Part II (appended to Section 23 series)

| ID | Question | Proposed default | Owner |
|---|---|---|---|
| OQ-P2-01 | Is the Android app a single multi-role app or separate apps per role? | Single app with capability-gated modules | Product/Architecture |
| OQ-P2-02 | How are SaaS subscription fees vs. freight payments classified under Play Billing policy in each launch market? | Subscriptions via Play Billing; freight via adapter; written policy review | Legal/Finance/Product |
| OQ-P2-03 | Is background location required, or does a foreground service suffice? | Foreground service only | Android Lead/Privacy |
| OQ-P2-04 | Which auth provider (ADR-005)? | Managed OIDC provider with MFA | Security |
| OQ-P2-05 | Is an enterprise self-hosted deployment in scope at launch? | No; Shared SaaS first (OQ-012) | Product |
| OQ-P2-06 | What are funded SLOs and DR targets? | Section 30.10/32.9 planning values | Architecture/Ops |
| OQ-P2-07 | Is the optional MCP ops layer wanted? | Defer (S3) | Ops |
| OQ-P2-08 | Minimum supported Android OS version? | Set from launch-market device analytics | Android Lead |

## 37.6 Risk Register (top items)

| ID | Risk | Likelihood | Impact | Control |
|---|---|---|---|---|
| RK-01 | Launch decisions unresolved delay build | High | High | Time-boxed decisions, flagged-off defaults |
| RK-02 | Play policy rejection (location, billing, deletion) | Medium | High | Early closed-test submission, pre-review, documented disclosures |
| RK-03 | Offline sync data loss or duplication | Medium | Very High | Idempotency, forbidden destructive migrations, offline test suite |
| RK-04 | OEM background restrictions break tracking/push | High | Medium | Foreground service, polling fallback, device lab |
| RK-05 | Cross-tenant leak | Low | Very High | RLS + app checks + matrix tests + pen test |
| RK-06 | Payment/subscription misclassification | Medium | High | Legal review, separation of flows |
| RK-07 | Scope growth beyond MVP | High | Medium | Traceability gate, flags, phase gating |
| RK-08 | Android hotfix latency (no rollback) | Medium | High | Staged rollout, kill switches, N−2 compatibility |
| RK-09 | Tracking data privacy complaint | Medium | High | Consent ledger, visible indicators, minimal retention |
| RK-10 | Cost overrun at scale (maps, SMS, storage) | Medium | Medium | Quotas, cost dashboards, provider fallback |

---

# 38. Final Status of Part II

**What is complete:** the expanded blueprint document — reconciliation, inventory, 52-item gap register, unified three-block architecture with single-source-of-truth rules and traceability matrix, full Back-end/Front-end/Database specifications, an 11-phase dependency-ordered roadmap with objectives, deliverables, acceptance criteria and risks, and the Google Play, testing, and release tracks.

**What is pending:** every implementation phase (PH-0 to PH-10). Phase 0 begins with stakeholder decisions, not code.

**What is blocked:** PH-7 (payments and subscriptions) on payment-provider, commercial-model, and Play-billing classification decisions; all code phases on repository access.

**Unverified items to confirm before relying on them:** current Play target-API requirement and Data safety fields (34), planning RPO/RTO and performance numbers (30.10, 31.11, 32.9), and all legal/tax statements, which require qualified review per market.

This document remains a **Review Draft** and still does not authorize implementation (Section 25 stands).

---

# Appendix A — Consolidated Traceability Seed (see 29.4)

The matrix in Section 29.4 is the authoritative seed. Each phase closure MUST append rows for every screen delivered in that phase using the same columns.

# Appendix B — Verification Checklist (per phase)

- [ ] All phase deliverables exist and are reviewed.
- [ ] Acceptance criteria listed for the phase executed and passed, evidence linked.
- [ ] Traceability matrix rows added; no feature lacks screen, API, or table.
- [ ] Contract tests and migration tests green; no breaking API change.
- [ ] Security checks (authorization matrix, tenant isolation, scans) green.
- [ ] Offline/idempotency tests green where the phase touches driver flows.
- [ ] GP/QA/RL track increments delivered (33.12).
- [ ] Data safety/privacy data map updated.
- [ ] Changelog updated; risks updated; ADR/OQ status updated.
- [ ] COMPLETE / PENDING / BLOCKED statement written.

# Appendix C — Phase Closure Record Template

```text
Phase: PH-__          Date: ____          Owner: ____
Objective met: Yes / Partially / No
Deliverables: [list with links]
Acceptance results: [criterion -> pass/fail -> evidence]
Changelog: [CHG ids]
COMPLETE: ...
PENDING: ...
BLOCKED: ... (blocker, owner, due date)
Risk delta: ...
Traceability delta: ...
Decisions updated: ADR/OQ ids
Approvals: Product ___  Architecture ___  Security ___  QA ___
```

# Appendix D — Preservation and Injection Procedure (for when code exists)

1. Freeze a baseline tag of the existing repository; record test results as the **golden baseline**.
2. Add components only in new modules/files or behind interfaces and feature flags; do not edit working code except for minimal, reviewed hook points (DI bindings, route registration).
3. Every PR touching existing files must state why a hook was unavoidable and attach a regression result against the golden baseline.
4. Database changes use expand/contract only (32.8).
5. If a defect in working code is found, record it, add a failing test, and fix under a separate, explicitly approved change; never fold it into feature work.
6. Run the full baseline suite at every phase gate; any regression blocks closure.

**End of Document (Part II)**
