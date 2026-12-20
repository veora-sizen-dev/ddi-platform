# Infrastructure

Reference topology §30.10: Shared SaaS first (container platform, managed
PostgreSQL HA + PITR, managed Redis, S3-compatible storage with versioning,
separate API/worker, WAF/CDN edge); Dedicated Cloud and Self-Hosted reuse the
same images (§17.4). Planning targets RPO ≤15m / RTO ≤4h are **unvalidated**
until a DR exercise records them (§32.9).

- `docker-compose.yml` — local/self-hosted: PostGIS, Redis, MinIO, api, worker
  (api/worker build from `apps/` once that workstream lands; data services run
  standalone today). Pin image digests before production.
- `.env.example` — every variable, placeholders only; prod secrets via secret
  manager/KMS (§30.11-30.12), rotation scheduled, scanning in CI.
- `ci/github-actions-ci.yml` — §36.3 skeleton; copy to `.github/workflows/ci.yml`
  at repo root. Environments dev/staging/prod, synthetic data only below prod
  (§36.2); trunk-based, SemVer backend, monotonic Android versionCode (§36.1).
