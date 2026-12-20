# ADR-009: Payment model

- **Status:** PROPOSED (not approved — Section 22 requires approval before relevant implementation)
- **Date:** 2026-12-20
- **Deciders:** Product / Architecture / Security (to be named)

## Context
Freight payments vs SaaS subscriptions; custody limits (30.5.4); money precision discrepancy 8.1 vs 32.2.

## Recommended default
Adapter interface (createIntent/authorize/capture/void/refund/verifyWebhook), double-entry immutable ledger, numeric(19,4)+ISO currency, DDI records state and does not hold funds unless licensed. Provider + capture timing open (OQ-005/006).

## Alternatives considered
Single hard-coded provider; platform custody at launch.

## Consequences
Webhook signature/replay/idempotency mandatory; daily reconciliation; tax per market config, never hard-coded.

## Approval
- [ ] Approved by: ____  Date: ____  (record dissent/conditions here; supersede with a new ADR rather than editing history)
