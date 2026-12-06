# ADR-003 — Audit trail and Idempotency-Key handling

- **Status:** PROPOSED
- **Date:** 2026-12-07
- **Owner:** Member 1 (Foundation and Security)
- **Related:** `docs/10-API-DOCUMENTATION.md` §5, `docs/08-BACKEND-ARCHITECTURE.md` §9,
  `AGENTS.md` §5 rule 8 and §8, `docs/decisions/ADR-001-member1-provisional-schema.md`

## Context

Member 1 owns the audit helper every mutating endpoint must call and the `Idempotency-Key` behaviour
`docs/10` §5 requires for imports and other retryable mutations. Both must be usable by later modules
without them inventing their own tables, filters or payload conventions.

## Decisions

### Audit

1. **One helper, one table.** `AuditService` writes into the existing append-only `audit_logs`
   table from `V4`. No new audit table is created and no existing table is altered.
2. **Same transaction.** `AuditService` is annotated `Propagation.MANDATORY`. An audit entry can
   therefore never commit alone, and a failed business change leaves no audit row.
3. **Full snapshots, not diffs.** `before_values` / `after_values` hold the whole record, matching
   what the database row-audit trigger stores. A field-level diff is derived when the audit UI is
   built, so the stored data is never lossy.
4. **Credentials are stripped.** `AuditPayloadSanitizer` replaces known sensitive keys
   (`password*`, `*token`, `secret`, `mfaSecret`, `apiKey`, …) with `[REDACTED]` at any nesting
   depth. Audit rows are exported and read by administrators, so a hash or token must never reach
   them.
5. **Request context.** `AuditContextFactory` fills actor, institution, IP, user agent and the
   correlation ID from the current request. `X-Forwarded-For` is ignored until a trusted proxy list
   exists. Only numeric IP literals are stored; `InetAddress.getByName("1.2.3")` would silently
   rewrite legacy shorthand to `1.2.0.3`, so IPv4 is validated directly and `InetAddress` is used
   only for literals containing `:`.
6. **Actions fixed by the schema.** `AuditAction` mirrors the `ck_audit_logs_action` list in `V4`.
   Adding an action requires a migration, not just a Java constant.

### Idempotency

7. **Key scope.** The uniqueness scope is `actor + method + path + key` (recorded in ADR-001). The
   same key on a different endpoint is a different request, so one module cannot consume another
   module's key.
8. **Durable, not in-memory.** Records live in the provisional `idempotency_keys` table so a replay
   is protected across restarts and instances. Expiry uses the database clock (`now()`), not JVM
   clocks.
9. **Fingerprint.** A SHA-256 of method, path, query string and raw body distinguishes "retry of the
   same request" from "same key, different payload". A different payload returns
   `409 IDEMPOTENCY_KEY_REUSED`.
10. **Outcome rules.**
    - Completed + same fingerprint → replay the stored status and JSON body, with
      `Idempotent-Replayed: true`.
    - Completed + different fingerprint → `409 IDEMPOTENCY_KEY_REUSED`.
    - Still running → `409 CONFLICT`; the client retries later.
    - Failed or expired → the key is taken over and the request executes again.
    - `5xx` results are stored as `FAILED`, never replayed, so a retry can succeed.
11. **Required keys are configuration.** No endpoint requires the header yet. Bulk/import paths opt
    in through `app.idempotency.required-paths`. A missing key there returns
    `400 IDEMPOTENCY_KEY_REQUIRED`; a present key must be a UUID.
12. **JSON only, authenticated only.** The filter buffers JSON request bodies (max 1 MiB stored
    responses) and skips multipart, because the import module hashes files by checksum. Anonymous
    requests (login) are not idempotent. The filter runs at order `-90`, after the security chain, so
    the actor is already known.
13. **Filter-level errors use the same envelope.** `ApiErrorWriter` renders `ApiError` for filters
    and (from Step 4) the security entry point, so no error path returns an empty body.

## Consequences

- Later members call `auditService.record*` inside their existing transaction; they do not add
  audit tables or triggers for Member 1 modules.
- Any endpoint that stores a keyed response must be safe to replay, i.e. side effects happen once and
  the response is the only observable effect.
- Purging `idempotency_keys` and `auth_token_revocations` past `expires_at` is a scheduled job for
  the hardening step (Step 9).
- The tables are **PROVISIONAL** (`V12`), consistent with the rest of the schema, and may be
  renumbered or folded into the database team's baseline before release.

## Open items

- `app.idempotency.required-paths` is empty until the import/export endpoints exist; the owner of
  those endpoints must add their patterns.
- Key retention (currently 24 hours) is a deployment setting, not a schema constant.
