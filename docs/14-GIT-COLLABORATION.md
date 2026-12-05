# 14 — Git Collaboration

> **Document ID:** DOC-14
> **Status:** Baseline v1.0 — 2026-12-06. Branch protection and CI settings are `[PROPOSED]` until they are configured on the confirmed GitHub remote.
> **Sources:** `AGENTS.md` §16; general engineering practice; official specification §26 (CI/CD).
> **Related:** [12 Testing](12-TESTING-STRATEGY.md) · [13 Roadmap](13-IMPLEMENTATION-ROADMAP.md) · [15 Deployment](15-DEPLOYMENT-GUIDE.md) · [16 Traceability](16-TRACEABILITY-MATRIX.md)

---

## 1. Current Repository State

| Fact | Status |
|---|---|
| Repository path | `D:\CIE & CO ATTAINMENT MANAGEMENT PLATFORM\CIE-CO-Attainment-Management-Platform` |
| Git initialised | yes |
| Commits | two scaffold commits at documentation baseline: `Initial commit` and `chore: initialize repository structure, docs, and gitignore` |
| Build files | none (`pom.xml`, `package.json` created in Phase 1) |
| Source code | none; `.gitkeep` scaffolds only |
| Documentation | this set, uncommitted at baseline |
| Default branch | `main` |
| Remote | `origin` → GitHub (`nikhith128/CIE-CO-Attainment-Management-Platform`) |

> Do not commit build output, real student data, the raw student-bearing workbook, or secrets. See §9.

---

## 2. Branching Model

Protected `main` + short-lived work branches. This is trunk-based with feature branches, not Git Flow.

```text
main ───●────────●────────●────────●────────●───►
         \      /  \      /  \      /  \      /
          feat   fix  docs   chore  hotfix
```

| Branch | Pattern | Lifetime | Merges into |
|---|---|---|---|
| Feature | `feature/<phase>-<slug>` | ≤ 5 days | `main` |
| Fix | `fix/<slug>` | hours–days | `main` |
| Docs | `docs/<slug>` | hours–days | `main` |
| Chore | `chore/<slug>` | hours–days | `main` |
| Hotfix | `hotfix/<slug>` | hours | `main` + tag |

**Examples**

```text
feature/p2-marks-grid
feature/p3-calculation-engine
fix/marks-optimistic-lock
docs/api-error-envelope
chore/ci-testcontainers
hotfix/export-formula-injection
```

**Rules**

- Branch from up-to-date `main`; rebase before opening a PR.
- Keep branches small and focused; split large work.
- Delete the branch after squash merge.
- Never commit directly to `main`.
- Never force-push a shared branch (`main`, release branches, or anyone else's branch).

---

## 3. Commit Convention

[Conventional Commits](https://www.conventionalcommits.org/) with a scope.

```text
<type>(<scope>): <short imperative summary>

<body: why, not just what>

<footer: requirement IDs, breaking change, issue>
```

| Type | Use |
|---|---|
| `feat` | New behaviour |
| `fix` | Defect fix |
| `docs` | Documentation only |
| `test` | Tests only |
| `refactor` | No behaviour change |
| `perf` | Performance |
| `chore` | Build/tooling/deps |
| `ci` | Pipeline |
| `style` | Formatting only |
| `revert` | Revert a commit |

**Examples**

```text
feat(calculation): add versioned CO percentage engine

Implements FR-CALC-004 with BigDecimal ROUNDUP at scale 2.
Adds boundary tests for 49.99/50/59.99/60/69.99/70.

Refs: FR-CALC-004, OQ-08
```

```text
fix(marks): reject marks above question maximum

Prevents FR-MARKS-004 regression; adds API and unit tests.

Refs: FR-MARKS-004, #142
```

**Rules**

- Imperative, lower-case summary, ≤ 72 characters.
- One logical change per commit; no "wip" on `main` history (squash removes it).
- Reference requirement IDs and the phase.
- Explain **why** in the body when the change is non-obvious.
- Never commit secrets, `.env`, real student data, or generated artefacts.

---

## 4. Pull Requests

### 4.1 Required

- At least **one approving reviewer** (two for calculation, security, or schema changes).
- CI green (lint, unit, architecture, integration, contract, secret scan).
- Branch up to date with `main`.
- PR description filled from the template.
- Traceability updated when a requirement/page/API/table/test changes.

### 4.2 PR template

```markdown
## Summary
What changed and why.

## Scope
- Phase:
- Requirement IDs:
- Docs updated:

## How to test
Steps, fixtures, commands.

## Screenshots
For UI changes (before/after, empty/loading/error/success).

## Risk and rollback
Schema/data changes, feature flags, rollback steps.

## Checklist
- [ ] Server-side authorization + scope tests
- [ ] Unit/integration/boundary tests
- [ ] Calculation parity/boundary tests (if applicable)
- [ ] Audit logging for mutations
- [ ] Accessibility checked (if UI)
- [ ] Docs + traceability updated
- [ ] No secrets/PII added
- [ ] No skipped/failing tests
```

### 4.3 Review focus

| Area | Reviewer checks |
|---|---|
| Correctness | Matches requirement + acceptance criteria; formulas exact |
| Security | Authorization on every resource; IDOR; input validation; no PII leaks |
| Data | Migrations forward-only; constraints; decimal precision; indexes |
| Tests | Boundary and failure cases; no skipped tests; deterministic |
| API | Contract updated; error codes; pagination; idempotency |
| UI | States, accessibility, no client-side authoritative calculation |
| Docs | Traceability, decision log, page/API/DB references |

### 4.4 Merge strategy

- **Squash merge** into `main`; the squashed message follows the commit convention.
- Delete the source branch.
- No merge commits on `main`.
- No self-approval for calculation, security, or schema changes.

---

## 5. Protected `main`

Enable on the repository host `[PROPOSED]`:

- Require PR before merging.
- Require 1 approval (2 for sensitive paths via CODEOWNERS).
- Require status checks to pass.
- Require branch to be up to date.
- Require conversation resolution.
- Restrict force-push and deletion.
- Linear history (squash only).
- Signed commits optional `[OPTIONAL]`.

**CODEOWNERS (illustrative)**

```text
# .github/CODEOWNERS
/docs/                  @academic-owner @tech-lead
/backend/.../calculation/ @tech-lead @academic-owner
/backend/.../auth/       @tech-lead
/infra/                 @devops
```

---

## 6. Versioning and Tags

- Semantic versioning for releases: `vMAJOR.MINOR.PATCH`.
- Tag releases on `main` after the deployment gate passes.
- Annotated tags with release notes.
- Pre-release tags: `v0.3.0-rc.1`.
- Never move or delete a published tag.
- The application exposes its build version at `/api/meta` `[OPTIONAL]`.

| Change | Version bump |
|---|---|
| Breaking API/DB contract | MAJOR |
| New feature, backward compatible | MINOR |
| Fix, docs, internal | PATCH |

---

## 7. Release and Hotfix Flow

```mermaid
flowchart LR
    A["feature branch"] --> B["PR + review"]
    B --> C["squash merge to main"]
    C --> D["CI + staging deploy"]
    D --> E["smoke + UAT"]
    E --> F["tag release"]
    F --> G["production deploy"]
    G --> H["post-deploy verification"]
```

**Hotfix**

1. Branch `hotfix/<slug>` from the release tag (or `main` if identical).
2. Minimal fix + regression test.
3. PR with expedited review (still requires approval).
4. Squash merge, tag patch release, deploy, verify.
5. Back-merge not needed with trunk-based flow; ensure `main` contains the fix.

**Rollback**

- Prefer roll-forward for code.
- Database migrations are forward-only; roll back by deploying the previous app version only if the schema is backward compatible. Destructive changes require an expand/contract plan.
- Feature flags can disable new behaviour without redeploy `[OPTIONAL]`.

---

## 8. Conflict Resolution

- Rebase your branch on `main`; resolve conflicts locally.
- Never resolve a conflict by discarding someone else's change without discussion.
- After resolving, re-run the full test suite.
- If a conflict reveals two valid academic rules, stop and follow the conflict protocol in `AGENTS.md` §3 (record an ADR; do not pick the easier option).
- Lockfiles: regenerate with the project's package manager; do not hand-merge.

---

## 9. What Must Never Be Committed

| Forbidden | Reason |
|---|---|
| `.env`, secrets, API keys, tokens | Security |
| Real student data or the unsanitized official workbook | Privacy |
| Build output (`target/`, `dist/`, `node_modules/`) | Noise/size |
| IDE/OS files (`.idea/`, `.vscode/` unless shared config, `Thumbs.db`, `.DS_Store`) | Noise |
| Logs, dumps, screenshots with PII | Privacy |
| Generated reports/exports | Contains student data |
| Large binaries | Repository size |

**Baseline `.gitignore` (to be finalised in Phase 1)**

```gitignore
# Build
target/
build/
dist/
out/
*.class
*.jar
node_modules/

# Env/secrets
.env
.env.*
!.env.example
*.pem
*.key

# IDE/OS
.idea/
.vscode/*
!.vscode/extensions.json
!.vscode/settings.json
.DS_Store
Thumbs.db

# Logs/temp
*.log
logs/
tmp/
*.tmp

# Test/coverage
coverage/
*.exec

# Generated artefacts
reports/
exports/
*.xlsx
*.xls
*.csv
# keep approved, sanitized fixtures explicitly:
!src/test/resources/fixtures/**/*.xlsx
!src/test/resources/fixtures/**/*.csv
```

> The blanket spreadsheet ignore protects against accidental student-data commits. Approved sanitized fixtures are whitelisted explicitly and reviewed.

---

## 10. Secrets and PII Hygiene

- Secrets come from environment variables or a secret manager; never defaults in code.
- Provide `.env.example` with placeholders only.
- Secret scanning runs in CI and pre-commit `[PROPOSED]`.
- Rotate any secret that was ever committed; deleting the file is not enough.
- Logs mask USN/email; do not log full student rows.
- Test fixtures are synthetic or sanitized; document the sanitization method.
- Screenshots in PRs use fake data.

---

## 11. Issue and Task Tracking

- Every task references a requirement ID (`FR-…`, `NFR-…`) and phase.
- Bugs include steps, expected/actual, environment, correlation ID, and severity.
- Definition of Ready: requirement clear, acceptance criteria, dependencies, open questions resolved.
- Definition of Done: see `AGENTS.md` §18 and `13` §15.
- A `[PENDING]` decision blocks the task; it is not "done with a guess".

**Suggested labels:** `phase-1`…`phase-7`, `area:calc`, `area:security`, `area:ui`, `type:bug`, `type:docs`, `blocked`, `needs-decision`, `priority:S1`…`S4`.

---

## 12. Documentation in Git

- Docs live with code; a behaviour change updates the relevant doc in the same PR.
- Renames keep cross-references valid; update `16` when pages/APIs/tables change.
- ADRs are immutable once approved; supersede with a new ADR.
- Do not rewrite shared history to hide mistakes; document the correction.

---

## 13. Commit and PR Checklist

**Before commit**

- [ ] Change is scoped and builds locally.
- [ ] Tests added/updated and passing.
- [ ] No secrets/PII/generated files staged.
- [ ] Formatting and lint clean.
- [ ] Docs/traceability updated.

**Before merge**

- [ ] PR description complete.
- [ ] CI green.
- [ ] Reviewer approved (2 for sensitive areas).
- [ ] Conflicts resolved and branch rebased.
- [ ] Rollback/risk noted.

---

## 14. Open Collaboration Decisions

| ID | Decision | Impact |
|---|---|---|
| GIT-01 | Repository host — GitHub (`origin` configured); branch protection not yet enabled | CI, CODEOWNERS, protection |
| GIT-02 | Whether signed commits are required | Identity |
| GIT-03 | Monorepo vs split frontend/backend repos | CI, releases |
| GIT-04 | Release cadence | Tags, environments |
| GIT-05 | Pre-commit hook tooling | Developer setup |

---

## 15. Document Control

| Version | Date | Change |
|---|---|---|
| 1.0 | 2026-12-06 | Initial branching, commit, PR, protection, release, hotfix, secret hygiene, and checklist policy. |

**Related documents:** [12 Testing](12-TESTING-STRATEGY.md) · [13 Roadmap](13-IMPLEMENTATION-ROADMAP.md) · [15 Deployment](15-DEPLOYMENT-GUIDE.md) · [16 Traceability](16-TRACEABILITY-MATRIX.md)