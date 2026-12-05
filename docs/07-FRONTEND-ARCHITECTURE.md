# 07 — Frontend Architecture

> **Document ID:** DOC-07
> **Status:** Baseline v1.0 — 2026-12-06. Framework is spec-recommended; supporting libraries are **proposed**.
> **Sources:** Official specification §5–§7, §22; repository `frontend/src` scaffold.
> **Related:** [04 Pages](04-PAGE-STRUCTURE.md) · [06 UI/UX](06-UI-UX-GUIDELINES.md) · [10 API](10-API-DOCUMENTATION.md) · [12 Testing](12-TESTING-STRATEGY.md)

---

## 1. Confirmed vs Proposed

| Decision | Status | Note |
|---|---|---|
| React + TypeScript SPA | `[CONFIRMED — SPEC]` | Spec §7. |
| Persistent sidebar, role-based screens | `[CONFIRMED — SPEC]` | Spec §6. |
| Vite build tool | `[PROPOSED]` | Not in spec. |
| React Router | `[PROPOSED]` | Route structure in `04`. |
| TanStack Query for server state | `[PROPOSED]` | Avoids duplicating server data in a global store. |
| React Hook Form + Zod | `[PROPOSED]` | Form state and schema validation. |
| Tailwind CSS (or equivalent token-based styling) | `[PROPOSED]` | No design system approved. |
| Vitest + React Testing Library + Playwright | `[PROPOSED]` | See `12`. |
| TanStack Virtual for the marks grid | `[PROPOSED]` | Large rosters. |
| Recharts/Chart.js | `[PENDING]` | Chart library decision. |
| Token storage strategy | `[PENDING]` | httpOnly cookie preferred; see §9. |

> No `package.json` exists yet. Creating the toolchain is a Phase 1 task, not part of this documentation phase.

---

## 2. Architectural Style

- **Feature-first modular SPA.** Each business capability owns its routes, components, hooks, API calls, and types.
- **Server-authoritative.** The frontend never computes official attainment results. It may show a clearly labelled preview using the same documented rules, but the server result wins.
- **Route-driven data loading.** Route loaders/queries fetch by URL params; filters live in the URL.
- **Composition over inheritance.** Small components, typed props, no hidden global state.
- **Accessibility and states are built in**, not added later.

```mermaid
flowchart TB
    R["Router<br/>role guards + lazy routes"] --> L["Layouts<br/>AppShell / Auth / Print"]
    L --> F["Feature modules<br/>pages + components + hooks"]
    F --> Q["Server-state hooks<br/>TanStack Query"]
    Q --> C["Typed API client<br/>/api"]
    C --> B["Spring Boot API"]
    F --> UI["Shared UI kit<br/>design tokens + a11y"]
    F --> FS["Form layer<br/>RHF + Zod"]
    Q --> CACHE[("Client cache")]
```

---

## 3. Folder Structure

Extends the existing scaffold. New folders are marked `+`.

```text
frontend/
├── public/
├── src/
│   ├── api/
│   │   ├── client.ts              # fetch wrapper, auth, errors, correlation ID
│   │   ├── endpoints/             # one module per backend area
│   │   │   ├── auth.ts
│   │   │   ├── institution.ts
│   │   │   ├── users.ts
│   │   │   ├── courses.ts
│   │   │   ├── students.ts
│   │   │   ├── assessments.ts
│   │   │   ├── marks.ts
│   │   │   ├── attendance.ts
│   │   │   ├── surveys.ts
│   │   │   ├── calculations.ts
│   │   │   ├── reports.ts
│   │   │   ├── actionPlans.ts
│   │   │   ├── reviews.ts        +
│   │   │   ├── configuration.ts
│   │   │   └── audit.ts          +
│   │   ├── queryKeys.ts
│   │   └── types.ts              # shared DTO types (or generated from OpenAPI)
│   ├── app/                      +
│   │   ├── App.tsx
│   │   ├── router.tsx
│   │   ├── providers.tsx
│   │   ├── guards.tsx
│   │   └── errorBoundary.tsx
│   ├── components/
│   │   ├── ui/                   # buttons, inputs, modal, tabs, badge…
│   │   ├── data/                 # DataTable, pagination, empty/loading
│   │   ├── charts/
│   │   ├── domain/               # MarksGrid, CoMappingMatrix, StatusBadge…
│   │   └── layout/               # AppShell, Sidebar, Header
│   ├── features/
│   │   ├── auth/
│   │   ├── dashboard/
│   │   ├── courses/
│   │   ├── students/
│   │   ├── assessments/
│   │   ├── marks/
│   │   ├── attainment/
│   │   ├── survey/
│   │   ├── reports/
│   │   ├── action-plans/
│   │   ├── configuration/
│   │   ├── admin/                +
│   │   ├── reviews/              +
│   │   └── notifications/        +
│   ├── layouts/
│   │   ├── AppLayout.tsx
│   │   ├── AuthLayout.tsx
│   │   └── PrintLayout.tsx       +
│   ├── hooks/                    +
│   ├── utils/
│   │   ├── format.ts
│   │   ├── validation.ts
│   │   ├── permissions.ts
│   │   └── csv.ts                +
│   ├── styles/                   +
│   │   ├── tokens.css
│   │   └── globals.css
│   └── main.tsx                  +
├── index.html                    +
├── package.json                  +
└── vite.config.ts                +
```

**Feature module pattern**

```text
features/marks/
├── pages/
│   └── MarksEntryPage.tsx
├── components/
│   ├── MarksGrid.tsx
│   ├── MarksCell.tsx
│   ├── ValidationSummary.tsx
│   └── SaveStatus.tsx
├── hooks/
│   ├── useMarks.ts
│   ├── useSaveMarks.ts
│   └── useGridKeyboard.ts
├── schemas.ts
└── types.ts
```

**Rules**

- A feature may import from `components/`, `api/`, `utils/`, and its own folder.
- Features must not import from another feature's internals. Shared domain components go in `components/domain/`.
- No API calls in presentational components; hooks own data access.
- No page imports another page.

---

## 4. Routing Strategy

### 4.1 Route Tree (Abridged)

```tsx
<Routes>
  <Route element={<AuthLayout />}>
    <Route path="/login" element={<LoginPage />} />
    <Route path="/forgot-password" element={<ForgotPasswordPage />} />
    <Route path="/reset-password" element={<ResetPasswordPage />} />
  </Route>

  <Route element={<RequireAuth><AppLayout /></RequireAuth>}>
    <Route path="/dashboard" element={<RequireRole roles={['COURSE_FACULTY']}><FacultyDashboard /></RequireRole>} />
    <Route path="/courses" element={<RequireRole roles={['COURSE_FACULTY']}><MyCourses /></RequireRole>} />

    <Route path="/courses/:courseId" element={<RequireCourseScope><CourseWorkspace /></RequireCourseScope>}>
      <Route index element={<CourseOverview />} />
      <Route path="outcomes" element={<CourseOutcomes />} />
      <Route path="students" element={<StudentRoster />} />
      <Route path="assessments" element={<AssessmentsPage />} />
      <Route path="assessments/:assessmentId" element={<AssessmentEditor />}>
        <Route index element={<AssessmentDetails />} />
        <Route path="questions" element={<QuestionsStep />} />
        <Route path="co-mapping" element={<CoMappingStep />} />
        <Route path="review" element={<ReviewStep />} />
      </Route>
      <Route path="assessments/:assessmentId/marks" element={<MarksEntryPage />} />
      <Route path="attendance" element={<AttendancePage />} />
      <Route path="surveys" element={<SurveysPage />} />
      <Route path="surveys/:surveyId/analytics" element={<SurveyAnalyticsPage />} />
      <Route path="attainment/co" element={<CoAttainmentPage />} />
      <Route path="attainment/po-pso" element={<PoPsoPage />} />
      <Route path="po-mapping" element={<PoMappingPage />} />
      <Route path="reports/students" element={<StudentReportsPage />} />
      <Route path="reports/students/:studentId" element={<StudentReportDetail />} />
      <Route path="reports/course" element={<CourseReportPage />} />
      <Route path="action-plans" element={<ActionPlansPage />} />
      <Route path="action-plans/:planId" element={<ActionPlanEditor />} />
      <Route path="import" element={<ImportCenter />} />
      <Route path="exports" element={<ExportCenter />} />
    </Route>

    <Route path="/admin/*" element={<RequireRole roles={['SYSTEM_ADMIN']}><AdminRoutes /></RequireRole>} />
    <Route path="/hod/*" element={<RequireRole roles={['HOD_REVIEWER']}><HodRoutes /></RequireRole>} />
    <Route path="/student/*" element={<RequireRole roles={['STUDENT']}><StudentRoutes /></RequireRole>} />

    <Route path="/profile" element={<ProfilePage />} />
    <Route path="/notifications" element={<NotificationsPage />} />
  </Route>

  <Route path="/403" element={<ForbiddenPage />} />
  <Route path="*" element={<NotFoundPage />} />
</Routes>
```

### 4.2 Routing Rules

- **Lazy load** every top-level feature route with `React.lazy`/dynamic import.
- **URL owns filters** (`?year=&semester=&section=&status=`) so views are shareable.
- **Deep links** to assessment steps, marks, and reports must work after refresh.
- **Course scope guard** verifies access via the server (e.g., `/api/courses/{id}` returns 403) — not by trusting the URL.
- **Return path** after login: validated same-origin path only (no open redirects).
- **Breadcrumbs** derive from route metadata, not hard-coded per page.
- **404 vs 403**: do not reveal existence of records the user cannot access.

### 4.3 Route Metadata

```ts
type RouteMeta = {
  title: string;
  requiredRoles?: Role[];
  requiredPermission?: string;
  courseScoped?: boolean;
  breadcrumb: (params: Params) => Crumb[];
};
```

Guards use metadata for UX; the API enforces the real check.

---

## 5. Component Organization

| Layer | Examples | Rules |
|---|---|---|
| **UI primitives** (`components/ui`) | Button, Input, Select, Modal, Tabs, Badge, Alert | No business logic; fully controlled; documented props; a11y built in. |
| **Data components** (`components/data`) | DataTable, Pagination, EmptyState, SkeletonTable | Generic, typed, no feature imports. |
| **Charts** (`components/charts`) | BarChart, Heatmap, ChartDataTable | Always provide a table alternative. |
| **Domain components** (`components/domain`) | MarksGrid, CoMappingMatrix, CoAttainmentTable, StatusBadge | Business-aware, reusable across pages. |
| **Feature components** | `features/marks/components/*` | Own page-specific composition. |
| **Layouts** | AppShell, Sidebar, Header, PrintLayout | Navigation and chrome only. |

**Naming:** `PascalCase.tsx` for components; `useX.ts` for hooks; `x.schema.ts` for Zod schemas; `x.types.ts` for types. Prefer named exports.

---

## 6. State Management

### 6.1 State Categories

| State | Tool | Example |
|---|---|---|
| Server state | TanStack Query | Courses, marks, attainment, survey analytics |
| URL state | Router search params | Filters, selected term, pagination |
| Form state | React Hook Form | Assessment editor, config form |
| Auth/session | Context + query cache | Current user, roles, permissions |
| Local UI state | `useState`/`useReducer` | Modal open, active tab fallback, grid draft |
| Cross-page client state | Context (minimal) | Sidebar collapsed, theme/density |

**Do not** mirror server data into a global store. **Do not** store authoritative calculated results in local state.

### 6.2 Query Conventions

```ts
export const queryKeys = {
  me: ['me'] as const,
  courses: (filters: CourseFilters) => ['courses', filters] as const,
  course: (id: string) => ['course', id] as const,
  assessments: (courseId: string) => ['course', courseId, 'assessments'] as const,
  marks: (assessmentId: string) => ['assessment', assessmentId, 'marks'] as const,
  coAttainment: (courseId: string, runId?: string) =>
    ['course', courseId, 'attainment', 'co', runId ?? 'latest'] as const,
};
```

- Query keys are centralized and typed.
- Mutations invalidate the smallest necessary key set.
- Long-running jobs are polled with backoff or subscribed to; no tight loops.
- Keep previous data during pagination for a stable UI.
- Set `staleTime` deliberately; marks and results are not "always fresh" by default.

### 6.3 Local Drafts

The marks grid and assessment editor keep a **local draft** with an explicit dirty state:

- Draft is not authoritative until saved.
- On save, send only changed rows/cells + a version token.
- On conflict (`409`), show a diff/reload dialog; never overwrite silently.
- Warn on navigation with unsaved changes (`beforeunload` + router blocker).

---

## 7. API Integration

### 7.1 Typed Client

```ts
type ApiError = {
  timestamp: string;
  status: number;
  code: string;
  message: string;
  details?: { field?: string; message: string }[];
  correlationId?: string;
  path: string;
};

async function api<T>(path: string, init?: RequestInit): Promise<T> {
  const res = await fetch(`/api${path}`, {
    ...init,
    credentials: 'include',
    headers: {
      'Content-Type': 'application/json',
      ...(init?.headers ?? {}),
    },
  });
  if (!res.ok) throw await normalizeError(res);
  return res.status === 204 ? (undefined as T) : res.json();
}
```

- One place attaches auth (cookie or bearer per approved strategy), correlation ID, and locale.
- One place normalizes errors into `ApiError`.
- `401` → redirect to login with return path (once, no loop).
- `403` → render permission state, log to client telemetry.
- `409` → caller handles conflict explicitly.
- `422/400` → field errors mapped to forms.
- `429` → show retry-after message.
- Abort in-flight requests on route change.
- Never put student PII in query strings.
- Prefer generated types from `docs/api/openapi.yaml` once available.

### 7.2 Root Data

- `/api/me` returns identity, roles, permissions, scopes, institution, active term.
- Cache it; refresh after role changes or re-login.
- Navigation filters by permissions but never relies on that for security.

---

## 8. Form Handling and Validation

- **React Hook Form** for state/performance; **Zod** for schema validation.
- Schema per feature (`schemas.ts`), shared between create/edit where sensible.
- Client validation mirrors server rules for UX; server remains authoritative.
- Field errors come from `ApiError.details` mapped by `field`.
- Numeric fields use string inputs internally to avoid floating-point issues; send exact strings/numbers as the API expects.
- Disable submit while pending; preserve values on failure.
- Unsaved-changes guard on route leave.
- Multi-step forms validate per step and on final submit.

**Example schema (marks cell)**

```ts
const markSchema = z.object({
  obtained: z
    .number({ invalid_type_error: 'Enter a number' })
    .min(0, 'Marks cannot be negative')
    .max(maxMarks, `Maximum is ${maxMarks}`),
  status: z.enum(['ENTERED', 'ABSENT', 'WITHHELD', 'EXEMPT']),
}).refine(v => v.status === 'ENTERED' || v.obtained === undefined, {
  message: 'A status cannot be combined with a numeric mark',
});
```

---

## 9. Authentication State and Route Protection

| Concern | Approach |
|---|---|
| Session | Server-issued session cookie (httpOnly, Secure, SameSite) **or** access/refresh token — `[PENDING OQ-17]` |
| Current user | `/api/me` query; cached; refetched on focus after inactivity |
| Roles/permissions | From server; never decoded from an unverified token on the client |
| Login redirect | `returnTo` validated as a relative same-origin path |
| Logout | Call API, clear cache, redirect to `/login` |
| Expiry | `401` → clear cache, redirect once, preserve draft locally where safe |
| MFA | Challenge step handled by auth flow if enabled |
| Route guard | `RequireAuth` + `RequireRole` + `RequireCourseScope` |
| Nav visibility | Filtered by permission; unauthorized deep link shows 403 |
| Student scope | `/student/*` only; server filters by identity |

> **Security note:** route guards are UX. Every request must still be authorized by the API.

---

## 10. Error Handling

| Layer | Behaviour |
|---|---|
| Root | Error boundary with safe message, correlation ID, reload/home actions |
| Route | Route-level error element; preserve navigation |
| Query | Retry only idempotent GETs (bounded); show error state with retry |
| Mutation | Inline/toast error; keep form values; map field errors |
| Grid | Cell/row markers + summary; failed save retains draft |
| Offline | Detect and show "you are offline"; block save; do not silently queue authoritative writes |
| Unknown | Log with correlation ID; show generic message; never expose stack traces |

**Error taxonomy (client):** validation, conflict, permission, not found, rate limit, server, network, unknown. Each has a distinct presentation.

---

## 11. Loading and Empty States

- **Skeletons** for initial loads; **inline spinners** for actions; **progress** for jobs.
- Avoid full-page spinners after first load.
- Empty states include: what is missing, why it matters, and a permitted next action.
- Distinguish "no data" from "no results for filters" (offer clear filters).
- Permission-aware empty states: "You do not have access" is not an empty state.
- Announce async status via `aria-live="polite"`.

---

## 12. Responsive Implementation

- Mobile-first CSS with the breakpoints in `06`.
- Sidebar becomes an off-canvas drawer below `lg`.
- Tables: horizontal scroll container with sticky key columns; simple lists switch to cards.
- Marks grid: minimum supported width; show a read-only notice on small screens.
- Charts: responsive containers; maintain readable labels; provide data table toggle.
- Touch targets ≥ 40px; avoid hover-only interactions.

---

## 13. Marks Grid Architecture (Critical)

```mermaid
flowchart LR
    R["Roster + questions<br/>(server)"] --> G["MarksGrid<br/>virtualized rows/cols"]
    G --> D["Local draft<br/>cell map + dirty set"]
    D --> V["Client validation<br/>(mirror only)"]
    V --> S["Save mutation<br/>changed cells + version"]
    S -->|200| OK["Saved state + new version"]
    S -->|409| C["Conflict dialog<br/>reload / review"]
    S -->|400| E["Field/row errors"]
```

**Key decisions**

- Virtualize rows (and columns if wide) with a fixed row height.
- Keep a `Map<studentId+questionId, MarkDraft>` for edits; diff on save.
- Sticky USN/name columns; sticky header.
- Keyboard model documented in `06` §4.10.
- Paste parser accepts TSV/CSV from Excel; preview before applying.
- Totals are preview-only and labelled; server recalculates authoritative totals.
- Autosave (if approved) batches changes and still shows explicit save state.
- Accessibility: grid semantics, row/column headers, live announcements.

---

## 14. Performance

| Technique | Where |
|---|---|
| Route-level code splitting | All features |
| Prefetch on hover/focus | Course/report links |
| Virtualization | Marks grid, large tables |
| Memoized selectors/columns | Data tables, matrices |
| Debounced search | List filters |
| Pagination | All list endpoints |
| Image/logo optimization | Institution branding |
| Bundle budget | CI check (proposed) |
| Avoid re-render storms | Isolate cell state; stable callbacks |

---

## 15. Frontend Testing

| Level | Tool | Coverage |
|---|---|---|
| Unit | Vitest | Utils, schemas, formatting, permission helpers |
| Component | RTL | Forms, tables, grid keyboard/paste, states |
| Integration | RTL + MSW | Page flows with mocked API, error/conflict handling |
| E2E | Playwright | Login → course → marks → calculation → report; HOD review |
| Accessibility | axe + manual | Critical flows, keyboard, screen reader |

Details and test IDs: [12 — Testing Strategy](12-TESTING-STRATEGY.md).

**Definition of done for UI:** loading/empty/error/success states, keyboard access, responsive check, tests for the primary path and one failure path.

---

## 16. Tooling and Quality Gates (Proposed)

| Tool | Purpose |
|---|---|
| Vite | Dev/build |
| TypeScript strict | Type safety |
| ESLint + Prettier | Lint/format |
| Stylelint (if CSS) | Style consistency |
| Vitest + coverage | Unit/component |
| Playwright | E2E |
| axe-core | Accessibility |
| `eslint-plugin-jsx-a11y` | Static a11y |
| Bundle analyzer | Size budget |

CI must run typecheck, lint, unit/component tests, build, and (on PR to main) E2E smoke.

---

## 17. Open Decisions

| ID | Decision | Impact |
|---|---|---|
| FD-01 | Router version and data-router usage | Loader patterns |
| FD-02 | Styling approach (Tailwind vs CSS modules vs MUI) | Component implementation |
| FD-03 | Auth storage (cookie vs token) | Security and client |
| FD-04 | Chart library | Attainment dashboards |
| FD-05 | OpenAPI type generation | API type safety |
| FD-06 | Autosave vs explicit save for marks (OQ-23) | Grid UX |
| FD-07 | Offline/draft persistence | Reliability |
| FD-08 | i18n requirement | Copy architecture |
| FD-09 | Browser support matrix | Polyfills/testing |

---

## 18. Document Control

| Version | Date | Change |
|---|---|---|
| 1.0 | 2026-12-06 | Initial frontend architecture. |
