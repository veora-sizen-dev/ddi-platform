# Decisions needed from the Platform Owner (PH-0 gate)

The spec (Sections 22–24) requires these before dependent production work.
Defaults below are already implemented as configuration/flags, so approving
them costs nothing; changing them later is cheapest now.

| # | Decision | Implemented default | If you choose differently |
|---|---|---|---|
| OQ-001 | Launch market | Algeria (DZ), DZD, ar/fr/en — the spec's own examples use DZD/Algiers | Change seed market + currency; legal/document rules per country |
| ADR-001 / OQ-P2-01 | App distribution | Web workspaces (Owner/Customer/Admin) + **one multi-role native Android app**, driver-first | Separate apps per role = more release overhead |
| OQ-002 | Independent providers/drivers | Hybrid model, market-flagged | Orgs-only simplifies verification |
| OQ-003/004 | MVP transport + cargo | Road freight; non-regulated cargo only, prohibited categories blocked | Each added class needs policy + verification rules |
| OQ-005/006 + OQ-P2-02 | Money model | Configurable: SaaS subscription (Play Billing, flag off) **separate from** freight payments (external provider, no custody) | Commission-only / both; needs legal + Play policy review either way |
| ADR-005 / OQ-P2-04 | Auth provider | Managed OIDC + MFA (adapter boundary in place) | Self-hosted IdP = more ops |
| ADR-010 / OQ-009/010 | Location privacy + POD | Tracking only inside active-job window; POD evidence policy-configurable (OTP/signature/photo) | Retention window is a legal call per market |
| ADR-012 | Maps/routing | Provider adapter; MapLibre candidate | Google Maps = cost + Play/terms review |
| OQ-013 | Commerce extension | **Enabled by default** per v1.2 Part III (Product Owners), flag-toggleable for logistics-only providers | Disabling returns to logistics-only mode |
| OQ-012 / OQ-P2-05 | Deployment tier | Shared SaaS first; dedicated/self-hosted later | Enterprise contract may force dedicated earlier |
| OQ-P2-03 | Background location | Foreground service during active trips only | Background location = stricter Play review |
| OQ-P2-08 | Min Android version | Set from launch-market device data | Lower min = more testing matrix |

Also required from you (accounts no code can create): Google Play Console
developer account, Firebase project (FCM), payment-provider account,
maps provider key, domain + hosting, and legal review of privacy/terms,
cargo liability (OQ-007), and tax/invoicing per market.

## v1.2 Section 50 open decisions (proposed defaults implemented)

| # | Decision (Sec. 50) | Proposed default | Gate |
|---|---|---|---|
| 50.1 | Launch markets + legal entities | DZ first (DZD, ar/fr/en), country-by-country enablement | W0 |
| 50.2 | Product-owner categories at launch | Retail + service providers first; restaurant/marketplace seller flag-gated | W2 |
| 50.3 | Commerce with logistics, or logistics-only first? | Commerce enabled (v1.2), per-provider disable for logistics-only | W2/W3 |
| 50.4 | Payment methods/currencies/taxes/refunds/payouts | External provider, no fund custody; SaaS subscription separate from freight/commerce payments; refund = request → authorization → provider result → ledger adjustment | W3/W5, legal review |
| 50.5 | Driver categories/vehicles/documents/background location | Road freight; foreground-service location during active trips only; document verification per market | W4, Play review |
| 50.6 | Tracking precision + POD evidence per service type | Policy-limited ETA/location for customers; POD OTP/signature/photo configurable | W4/W5 |
| 50.7 | Launch languages | ar/fr/en for DZ; **Hebrew excluded from the interface language list** (implemented, Sec. 39.3) | W0 |
| 50.8 | Mandatory integrations | Maps, identity (OIDC), payment, push first; POS/ERP/CRM/accounting via adapter/webhooks later | W1-W3 |
| 50.9 | Analytics consent boundaries | Operational analytics by default; product/marketing analytics consent-gated, pseudonymized | W5 |
| 50.10 | Optional modules feature-flagged | Loyalty, recommendations, advanced WMS/promotions, AI support, multi-region (W6) | W6 |

Each Section 50 item needs an owner, target date, and decision record before
its phase gate closes (Sec. 51). Also outstanding: create the private
`ddi-platform` GitHub repository and grant the Muse GitHub App access —
repo creation via the App is permission-blocked (403), which blocks pushing
the snapshot and running Android CI.
