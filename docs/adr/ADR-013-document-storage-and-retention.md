# ADR-013: Document storage and retention

- **Status:** PROPOSED (not approved — Section 22 requires approval before relevant implementation)
- **Date:** 2026-12-20
- **Deciders:** Product / Architecture / Security (to be named)

## Context
Evidence/identity documents in object storage (8.1, 30.11, 32.10-32.11).

## Recommended default
S3-compatible storage (MinIO local), metadata in PostgreSQL, presigned URLs, malware scan + MIME validation before AVAILABLE, versioning + lifecycle per retention_policies, legal holds override purge.

## Alternatives considered
Blobs in PostgreSQL; local disk.

## Consequences
Field-level encryption for sensitive metadata; secure sharing via short-lived URLs only.

## Approval
- [ ] Approved by: ____  Date: ____  (record dissent/conditions here; supersede with a new ADR rather than editing history)
