# Database (PostgreSQL + PostGIS)

Spec: Sections 8, 30.4-30.5, 32. Migrations are **expand-only/additive**
(expand → migrate → contract, §32.8); previous API/Android release must keep
working against the migrated schema. Roll-forward preferred; destructive
operations need an ADR + verified backup point.

| File | Contents |
|---|---|
| `migrations/0001_core_vertical_slice.sql` | All §8.2 core entities, constraints (DBR-001..008), indexes (§32.5), partitioned `tracking_events`/`audit_logs`/`outbox_events`, RLS, immutability guards |
| `migrations/0002_part2_platform_and_remaining.sql` | §32.4 Part II tables (subscriptions, entitlements, devices, flags, market config, quotas, privacy), platform-owner config/lifecycle tables, pricing rules, webhook/job visibility |
| `seeds/001_reference_data.sql` | Permissions, launch feature flags (§30.9), retention policy placeholders. Idempotent; no users/secrets/market invented |

## Key invariants enforced in DB
- One active assignment per job: partial unique index `assignments_one_active_per_job_uq`
  (`RESERVED/ACCEPTED/ACTIVE`) — DB-AC-02.
- Idempotency: `UNIQUE(actor_id, operation_scope, key)`; key reuse with different
  `request_hash` is an API-layer 409 (§9.8).
- Quotes immutable once non-DRAFT (trigger); new price = new `version`,
  `UNIQUE(order_id, provider_profile_id, version)`.
- POD evidence immutable (only review status may change); ledger/audit/consents/
  subscription-events/document-reviews append-only (trigger + revoke grants, §8.4).
- Ledger balanced per `transaction_group_id` via deferred constraint trigger (DB-AC-03).
- One active subscription per tenant; one pending invite per org/email; one active
  membership per org/user; driver availability overlap exclusion (GiST).

## Tenancy & RLS (defense in depth, §30.4)
Application authorization (§7) is primary; RLS is the second wall. API must, per
transaction: `SET LOCAL app.tenant_id = '<uuid>'` (and `app.user_id`). Missing
setting ⇒ tenant tables return no rows (fail closed). App DB role: non-superuser,
no `BYPASSRLS`; outbox relay / break-glass use separate audited roles with narrow
grants (relay needs cross-tenant read of `outbox_events` only). Customer-owned rows
with nullable `tenant_id` (pre-provider orders/cargo) need an explicit owner-access
policy or service-path tenant assignment before launch — tracked as an open item,
do not loosen policies ad hoc. Cross-tenant disclosure paths are finite (§30.4.4).

## Partitioning & retention (§32.7, §32.11)
`tracking_events`, `audit_logs`, `outbox_events`, `notification_deliveries` are
monthly range-partitioned (outbox → daily at volume) with a default partition as
failure safety net. Ops job must pre-create ≥3 future partitions and page if
missing; detach/archive per `retention_policies`, suppressed by `legal_holds`.
Rows in a `*_default` partition mean the job failed — move them out promptly.

## Apply / validate (local)
```bash
docker compose -f ../infrastructure/docker-compose.yml up -d postgres
psql "$DATABASE_URL" -v ON_ERROR_STOP=1 -f migrations/0001_core_vertical_slice.sql
psql "$DATABASE_URL" -v ON_ERROR_STOP=1 -f migrations/0002_part2_platform_and_remaining.sql
psql "$DATABASE_URL" -v ON_ERROR_STOP=1 -f seeds/001_reference_data.sql
```
Large-table follow-ups: `CREATE INDEX CONCURRENTLY`, `NOT VALID` + `VALIDATE`
constraints, batched backfills (§32.8). Backup/PITR/restore drills: §32.9,
see `docs/operations/runbook.md`. Encryption: TLS + at-rest KMS + field-level
envelope encryption for payout/push/purchase-token data (§32.10).
