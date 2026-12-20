# Operations Runbook (stub — exercise before launch, §16.4/§36.9)

Owners/on-call rota/escalation contacts: **TO BE FILLED** (RG-10). Severity
SEV1-SEV4, incident commander, blameless postmortem (§36.9). Dashboards/alerts
per §30.15 (API RED, DB, queue/outbox lag, business, mobile, subscriptions,
security). SLOs map to NFR-001..003; exhausted error budget pauses features.

## First checks (any incident)
1. `/health/live`, `/health/ready`; platform monitoring: queues/outbox lag, DB
   connections/replication lag/lock waits, 5xx ratio, crash-free rate.
2. Recent deploys, flag/config changes (`platform_config_versions`, audit log),
   app release rollout state. Prefer kill-switch/flag off over rollback (§36.5).
3. Correlate by `correlation_id` across API, outbox, jobs, audit (§16.2).
   Logs are PII-redacted — never paste tokens/OTPs/addresses into tickets.

## Playbooks
- **Outbox lag > 60s / DLQ growth:** check relay worker + Redis, poison event
  isolation per aggregate (§10.4); replay from outbox (consumers idempotent);
  never edit/delete outbox rows by hand.
- **Assignment conflicts spike:** verify partial unique index intact; check offer
  expiry job; conflicts are expected under concurrency — user-visible errors are not.
- **Cross-tenant suspicion (SEV1):** freeze affected tenant, preserve audit logs,
  verify RLS policies + app role has no BYPASSRLS, privacy-incident procedure
  with Legal (§36.9) before any disclosure.
- **Subscription/RTDN failures:** verify Pub/Sub signature path, replay
  `subscription_events` (provider_event_id dedupe), run hourly Play sync backstop;
  billing must never block safety/POD for active jobs (§30.5.3).
- **Payment webhook failures:** signature/timestamp/replay checks (§30.5.4);
  reconcile provider report vs `payment_transactions`; corrections by ledger
  reversal only — ledger is immutable.
- **POD/tracking degradation:** check document scan queue/quarantine, tracking
  partition creation (missing future partition pages, §32.7), default-partition rows.
- **Bad release:** backend redeploy previous image; Android halt rollout +
  higher-versionCode hotfix + server flags (no downgrade exists, §36.5);
  raise min-version only per §36.6.
- **Backup/restore/DR:** PITR + daily base backups, separate account/region;
  weekly automated restore test, quarterly game day; a backup counts only after
  a recorded successful restore (§32.9). Planning RPO ≤15m/RTO ≤4h unvalidated.
- **Break-glass/impersonation:** reason + time-box + step-up + full audit (§30.11).
- **Retention purge failure:** stop purge, check `legal_holds` honored, never
  partial-purge without a log (§30.7).

## Routine
Partition pre-creation check, index-usage review (quarterly, §32.5), secret/key
rotation (§30.12), dependency/SBOM scan review, restore-test evidence,
flag/kill-switch off-state tests, tabletop exercise of this runbook.
