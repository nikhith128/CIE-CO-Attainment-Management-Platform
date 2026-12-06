# ADR-002 — Shared API utilities (errors, correlation ID, pagination)

- **Status:** PROPOSED
- **Date:** 2026-12-06
- **Owner:** Member 1 (Foundation and Security)
- **Related:** `docs/10-API-DOCUMENTATION.md` §2–§4, `docs/08-BACKEND-ARCHITECTURE.md` §8,
  `docs/11-CALCULATION-LOGIC.md` (no formula impact), `AGENTS.md` §8 and §15

## Context

Member 1 owns the shared utilities every other backend module will use. `docs/10` fixes the error
envelope and pagination shape but leaves several implementation choices open ("rejected or clamped
— choose one and test"). Those choices must be recorded so later modules do not diverge.

## Decisions

1. **Error envelope.** One `ApiError` record with the documented fields
   `timestamp`, `status`, `code`, `message`, `details[]`, `correlationId`, `path`.
   `details` is always serialized, as an empty array when there is nothing to report, so clients can
   rely on the key being present. `timestamp` is pinned to ISO-8601 UTC
   (`yyyy-MM-dd'T'HH:mm:ss'Z'`) on the record itself, so the contract does not depend on which
   `ObjectMapper` a module happens to use.
2. **One handler.** `GlobalExceptionHandler` is the only `@RestControllerAdvice`. Expected failures
   are thrown as typed `ApiException` subclasses (`ValidationException`, `NotFoundException`,
   `ConflictException`, `ForbiddenException`, `UnauthorizedException`, `PolicyException`); framework
   exceptions are mapped in the same class; anything else becomes `500 INTERNAL_ERROR` with no
   internal detail in the response.
3. **Error-code catalogue.** Only codes in `docs/10` §3.3 that Member 1 uses are declared, plus three
   additions required by framework statuses the document lists in §3.2 but does not name:
   `IDEMPOTENCY_KEY_REQUIRED`, `METHOD_NOT_ALLOWED` (405), `UNSUPPORTED_MEDIA_TYPE` (415).
   Roster, marks, assessment, mapping, calculation, survey, action-plan and import/export codes are
   added by the members who own those modules.
4. **Account lockout status.** `AUTH_ACCOUNT_LOCKED` returns `401`, because `docs/10` §3.2 lists
   `401` for failed authentication and does not list `423`.
5. **Page size.** `page` defaults to `0`, `size` to `25`, maximum `100`. Out-of-range values are
   **rejected with `400`**, not clamped: a client asking for 500 rows should learn its request was
   not honoured rather than silently receive 100.
6. **Sorting.** Every list endpoint passes an explicit allow-list. Unknown fields and invalid
   directions return `400`. If the client's sort does not already contain `id`, `id,asc` is appended
   as a tiebreaker so pages cannot shift between requests.
7. **Correlation ID.** `X-Correlation-Id` is read from the request and echoed on the response. A
   client value is accepted only when it matches `[A-Za-z0-9._-]{8,64}`; otherwise a UUID is
   generated. This blocks header/log/response injection. The ID is stored in the MDC key
   `correlationId` and in a request attribute for error responses. The filter runs before the Spring
   Security chain so `401` responses carry it too.
8. **Security error bodies.** `401`/`403` produced directly by the Spring Security chain still have
   empty bodies at this step. Converting them to the envelope belongs to the authentication and RBAC
   steps (4 and 5), which install the entry point and access-denied handler.

## Consequences

- Later modules add error codes and sort allow-lists but must not create another exception handler.
- `PageResponse` keeps Spring Data `Page` out of the API surface.
- If the team later prefers clamped page sizes, only `PageRequestFactory` and its tests change.

## Open items

- `docs/10` §2.4 describes a `data`/`meta` wrapper for single-resource responses. Member 1 uses this
  only for collections so far; the single-resource wrapper is added when the first setup endpoint is
  built (Step 6), and the shape should be confirmed then.
