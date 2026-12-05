# 06 — UI/UX Guidelines

> **Document ID:** DOC-06
> **Status:** Baseline v1.0 — 2026-12-06. **Design recommendations are proposals** — no visual identity has been approved.
> **Sources:** Official specification §5–§6, §24; accessibility requirements §22.
> **Related:** [04 Pages](04-PAGE-STRUCTURE.md) · [07 Frontend](07-FRONTEND-ARCHITECTURE.md) · [03 Roles](03-USER-ROLES-AND-PERMISSIONS.md)

---

## 1. Design Principles

| Principle | What it means in this product |
|---|---|
| **Academic clarity** | Numbers, units, and calculation status are unambiguous. Every percentage/level is labelled. |
| **Trust through traceability** | Show calculation version, timestamp, and drill-down to evidence. No "magic" numbers. |
| **Efficient data entry** | The marks grid is optimized for speed and accuracy: keyboard-first, bulk paste, clear validation. |
| **Progressive disclosure** | Show summaries first; reveal question/student evidence on demand. |
| **Consistency** | Same patterns for tables, forms, status, and confirmations across all modules. |
| **Accessible by default** | Keyboard, contrast, labels, and screen-reader semantics are part of the component, not an afterthought. |
| **Calm, professional tone** | Avoid gamification, novelty animations, or decorative clutter. |
| **Explicit state** | Draft/locked/stale/approved are always visible; destructive actions always confirmed. |

> **Status:** all colours, type choices, spacing, and component styles below are `[PROPOSED]` until a design owner approves them.

---

## 2. Design Tokens

### 2.1 Colour System (Proposed)

**Brand / primary**

| Token | Hex | Use |
|---|---|---|
| `primary-50` | `#EEF2FF` | Selected rows, subtle backgrounds |
| `primary-100` | `#E0E7FF` | Hover tints, badges |
| `primary-600` | `#1D4ED8` | Primary buttons, links, active nav |
| `primary-700` | `#1E40AF` | Button hover/pressed |
| `primary-900` | `#1E3A8A` | Headings, brand mark |

**Neutrals**

| Token | Hex | Use |
|---|---|---|
| `neutral-0` | `#FFFFFF` | Surfaces |
| `neutral-50` | `#F8FAFC` | App background |
| `neutral-100` | `#F1F5F9` | Table header, muted panels |
| `neutral-200` | `#E2E8F0` | Borders, dividers |
| `neutral-400` | `#94A3B8` | Disabled text, icons |
| `neutral-600` | `#475569` | Secondary text |
| `neutral-900` | `#0F172A` | Primary text |

**Semantic**

| Token | Hex | Use | Text contrast note |
|---|---|---|---|
| `success-700` | `#15803D` | Approved, saved, met target | Use white text on solid; dark text on tint |
| `warning-700` | `#B45309` | Stale, attention, returned | Pair with icon |
| `danger-700` | `#B91C1C` | Errors, destructive, below target | Pair with icon |
| `info-700` | `#0369A1` | Informational, help | Pair with icon |
| `success-50` | `#F0FDF4` | Success tint | — |
| `warning-50` | `#FFFBEB` | Warning tint | — |
| `danger-50` | `#FEF2F2` | Error tint | — |
| `info-50` | `#F0F9FF` | Info tint | — |

**Chart palette (proposed, colour-blind aware)**

`#1D4ED8`, `#0F766E`, `#B45309`, `#7E22CE`, `#BE123C`, `#4D7C0F`

**Rules**

- Never use colour alone to convey status; pair with text and an icon.
- Do not use red/green as the only differentiator for met/below target.
- Tints are for backgrounds; use strong tokens for text/icons.
- Verify contrast at WCAG AA (4.5:1 for normal text, 3:1 for large text and UI boundaries).

### 2.2 Typography (Proposed)

| Role | Size / line height | Weight |
|---|---|---|
| Display | 30/36 | 700 |
| H1 | 24/32 | 700 |
| H2 | 20/28 | 600 |
| H3 | 18/26 | 600 |
| Body | 14/22 | 400 |
| Body strong | 14/22 | 600 |
| Small | 12/18 | 400 |
| Caption / table meta | 12/16 | 500 |
| Numeric (tabular) | 14/20, `font-variant-numeric: tabular-nums` | 400/600 |

**Family:** `Inter`, `Segoe UI`, `Roboto`, system sans-serif. Monospace for USNs/codes if institution prefers: `ui-monospace`.

**Rules**

- Use tabular numerals for marks, percentages, and totals.
- USNs are uppercase and never wrapped mid-token.
- Avoid more than three type sizes in one card.
- Minimum body size 14px; 16px preferred for long-form instructions.

### 2.3 Spacing, Radius, Elevation

| Token | Value |
|---|---|
| `space-1` | 4px |
| `space-2` | 8px |
| `space-3` | 12px |
| `space-4` | 16px |
| `space-5` | 20px |
| `space-6` | 24px |
| `space-8` | 32px |
| `space-10` | 40px |
| `space-12` | 48px |

Base unit: **4px**. Use 8px rhythm for layout, 12–16px for card padding.

| Token | Value | Use |
|---|---|---|
| `radius-sm` | 6px | Inputs, badges |
| `radius-md` | 8px | Buttons, cards |
| `radius-lg` | 12px | Modals, large panels |
| `shadow-sm` | `0 1px 2px rgba(15,23,42,.06)` | Cards |
| `shadow-md` | `0 8px 24px rgba(15,23,42,.12)` | Modals/drawers |

### 2.4 Layout Grid

| Breakpoint | Width | Sidebar | Content |
|---|---|---|---|
| `sm` | < 640px | Off-canvas | Full width, 16px padding |
| `md` | 640–767px | Off-canvas | Full width, 20px |
| `lg` | 768–1023px | Collapsed (icons) | Fluid, 24px |
| `xl` | 1024–1279px | 240px | Fluid, 24px |
| `2xl` | 1280–1535px | 264px | Max 1440px content |
| `3xl` | ≥ 1536px | 280px | Max 1600px content |

- 12-column grid for dashboards/forms; tables and grids may break out to full width.
- Page header height: 56–64px.
- Sticky table/grid headers below the page header.

---

## 3. Application Chrome

### 3.1 Sidebar

| Aspect | Specification |
|---|---|
| Width | 264px expanded; 72px collapsed |
| Groups | Role-filtered; max two levels; active item highlighted with `primary-50` + `primary-700` text + left bar |
| Icons | 20px line icons; label always visible when expanded |
| Course context | Course-scoped items show the active course code in a context chip |
| Collapse | Persist user preference |
| Mobile | Off-canvas drawer with overlay; close on navigation |
| Accessibility | `nav` landmark; current page `aria-current="page"`; keyboard operable |

### 3.2 Header

| Element | Specification |
|---|---|
| Breadcrumbs | Course-scoped pages show `Dashboard / Courses / 1BCS302 / Marks` |
| Term chip | Active academic year + semester |
| Global search | Optional; searches courses/students within scope; keyboard shortcut `/` |
| Notifications | Bell with unread count; popover preview; link to PG-81 |
| Profile menu | Name, role, profile, sign out |
| Calculation badge | On result pages, show policy version + last run time |

### 3.3 Page Header Pattern

```text
[Back]  Page title                         [Secondary action] [Primary action]
        Supporting sentence / metadata
──────────────────────────────────────────────────────────────────────────────
Context chips: Course · Term · Section · Status · Last calculated
```

---

## 4. Components

### 4.1 Buttons

| Variant | Use | Style |
|---|---|---|
| Primary | Main action on a page | Solid `primary-600`, white text |
| Secondary | Alternative action | White surface, `neutral-200` border, `neutral-900` text |
| Ghost | Tertiary/inline | Transparent, `primary-700` text |
| Danger | Destructive | Solid `danger-700` or danger outline |
| Link | Navigation | Underline on hover |

**Sizes:** sm (32px), md (40px), lg (48px). Minimum touch target 40×40px (44px preferred).

**States:** default, hover, focus-visible (2px ring), active, disabled, loading (spinner + label preserved), destructive confirm.

**Rules**

- One primary button per page region.
- Disable + explain when prerequisites are missing; do not hide the reason.
- Loading buttons prevent double-submit.
- Destructive actions require a confirmation dialog naming the object.

### 4.2 Form Controls

| Control | Requirements |
|---|---|
| Text input | Visible label, optional help text, inline error, max length, autocomplete where relevant |
| Numeric input | Right-aligned, tabular numerals, min/max, step, no free-text symbols |
| Select / combobox | Searchable when > 10 options; keyboard navigable; clear selection |
| Date picker | Typed input + calendar; ISO display; timezone-aware where relevant |
| Toggle | Immediate or staged save clearly indicated |
| Checkbox/radio | Group label; large hit area; no pre-selected destructive defaults |
| File upload | Drag/drop + browse; type/size hint; progress; replace/cancel |
| Textarea | Character count; auto-grow within limits |

**Validation display**

- Validate on blur and on submit; do not scream while typing.
- Error text below the field, linked with `aria-describedby`.
- Summary at the top for long forms with links to fields.
- Server errors map to fields where possible; otherwise a page-level alert.

### 4.3 Tables

| Feature | Specification |
|---|---|
| Header | Sticky; sortable columns with `aria-sort`; tabular numerals for numbers |
| Density | Comfortable (default) / compact (user toggle for grids) |
| Row actions | Overflow menu or inline icon buttons with accessible labels |
| Selection | Checkbox column with select-all; bulk action bar |
| Pagination | Page size 20/50/100; total count; page controls |
| Empty | Column headers remain; centered message + CTA |
| Loading | Skeleton rows; preserve column widths |
| Error | Inline alert above table with retry |
| Long text | Truncate with tooltip; never hide required identity fields |
| Sticky columns | Student USN/name sticky in marks/roster grids |
| Mobile | Horizontal scroll for data tables; card list for simple lists |

### 4.4 Cards and KPIs

- KPI card: label, value (tabular), unit, trend/context, optional target.
- Max 6 KPI cards per row; wrap on smaller screens.
- Do not use a KPI card for a long sentence.
- Always state the unit: `%`, `level 0–3`, `marks`, `responses`.

### 4.5 Tabs, Breadcrumbs, Steppers

| Component | Rules |
|---|---|
| Tabs | Routed where shareable; active state visible; overflow scroll; no more than 8 top-level tabs |
| Breadcrumbs | Reflect hierarchy; current page not a link; truncate middle segments |
| Stepper | Show completed/current/upcoming; allow backward navigation; block forward on validation; show error count per step |

### 4.6 Modals and Drawers

| Aspect | Modal | Drawer |
|---|---|---|
| Use | Confirmations, short focused forms | Create/edit with context, detail inspection |
| Width | 480–720px | 400–560px |
| Behaviour | Focus trap; `Esc` closes unless destructive; return focus on close | Same |
| Content | Title, description, body, footer actions | Header, scrollable body, sticky footer |
| Destructive | Explicit object name + consequence + confirm | Same |

### 4.7 Notifications and Alerts

| Type | Placement | Behaviour |
|---|---|---|
| Toast | Bottom-right | Auto-dismiss 4–6s; success/transient; not for errors requiring action |
| Inline alert | Within page/section | Persistent; dismissible only if safe |
| Banner | Page top | Stale results, policy change, impersonation (not supported) |
| Field error | Below field | Linked via `aria-describedby` |
| Notification center | PG-81 | Read/unread, grouped by type |

**Rules:** every error includes what happened, what to do, and a correlation ID where server-side.

### 4.8 Status Indicators

Use text + icon + colour. Proposed mapping:

| Status | Token | Icon suggestion |
|---|---|---|
| Draft | `neutral-600` | Pencil |
| Published | `info-700` | Eye |
| Locked | `neutral-900` | Lock |
| Calculated | `success-700` | Calculator/check |
| Stale | `warning-700` | Refresh/alert |
| Submitted | `info-700` | Send |
| Under review | `warning-700` | Clock |
| Approved | `success-700` | Check circle |
| Returned | `danger-700` | Undo |
| Failed | `danger-700` | X circle |
| Archived | `neutral-400` | Archive |

### 4.9 Charts

| Chart | Use | Rules |
|---|---|---|
| Bar | CO/PO comparison, distributions | Sort meaningfully; label axes; show target line |
| Stacked bar | Survey rating distribution | Legend with values; accessible table alternative |
| Heatmap | CO×PO coverage, completion by course | Text values in cells; not colour-only |
| Histogram | Student score distribution | Bin labels; count axis |
| Line/trend | Multi-cycle attainment | Only when historical data exists; label cycles |
| Gauge/donut | Completion percentage | Use sparingly; always show numeric value |

**Accessibility:** provide a data table or summary for every chart; keyboard-focusable points where feasible; do not rely on hover only.

### 4.10 Marks Grid (Special Component)

This is the highest-risk UI. Requirements from spec §6:

| Requirement | Implementation |
|---|---|
| Sticky identity | USN + name columns frozen; row header visible while scrolling |
| Keyboard | Arrow keys move cells; Enter moves down; Tab moves right; Shift+Tab left; Escape cancels edit |
| Editing | Type to edit; Enter commits; Esc reverts; invalid cell stays focused with error |
| Bulk paste | Paste TSV block from Excel; preview mapping; validate before apply |
| Dirty state | Cell-level dot/outline; header "Unsaved changes"; save button enabled |
| Save states | Saving / Saved at HH:mm / Failed (retry) |
| Validation | Red outline + tooltip; row-level error count; summary bar |
| Missing vs zero | Status selector (Entered/Absent/Withheld/Exempt/Not entered); zero is a real value |
| Totals | Computed columns read-only; recompute on client for preview only, server authoritative |
| Undo | Undo last unsaved change; after save, changes require edit/audit |
| No silent overwrite | Conflict dialog shows current vs your value |
| Accessibility | Grid role with row/column headers; announce save/validation via live region |
| Mobile | Read-only notice; editing requires tablet/desktop |

### 4.11 Report / Print Styles

- A4 portrait default; landscape for wide matrices.
- Header: institution branding, course metadata, academic term.
- Footer: calculation version, generated timestamp, page X of Y.
- Approval signature blocks where configured.
- Print CSS hides navigation/actions; preserves tables and charts.
- Charts must not split awkwardly across pages; use page-break rules.

---

## 5. Page Patterns

### 5.1 List Page

1. Page header + primary action.
2. Filter/search bar.
3. Bulk action bar (when selection exists).
4. Table with status and row actions.
5. Pagination.
6. Empty/loading/error states.

### 5.2 Detail Page

1. Breadcrumb + title + status.
2. Metadata description list.
3. Primary content (tabs/sections).
4. Side panel for context/actions (optional).
5. Audit/version link.

### 5.3 Form Page

1. Sectioned fields with clear headings.
2. Inline validation.
3. Sticky save/cancel bar.
4. Unsaved-changes guard on navigation.
5. Success feedback and next-step link.

### 5.4 Wizard

1. Step indicator with counts.
2. One concern per step.
3. Validate before advancing; allow backward.
4. Review step before commit.
5. Result step with next actions.

### 5.5 Dashboard

1. Context header (term, department/course).
2. KPI row.
3. Alerts/actions.
4. Primary chart/table.
5. Drill-down links.
6. "Last updated" timestamp.

---

## 6. Content and Microcopy

| Rule | Example |
|---|---|
| Name the object and consequence | "Lock marks for CIE-I? Faculty will not be able to edit until an admin unlocks it." |
| Use active voice | "Import 42 students" not "Students will be imported" |
| Avoid jargon where possible | "Marks" / "CO attainment" with tooltips for acronyms |
| State units | "60% target", "Level 2 of 3", "30 / 50 marks" |
| Be specific about scope | "This course" vs "all courses in the department" |
| Errors explain recovery | "3 rows have marks above the maximum. Fix Q2a (max 10) and retry." |
| No blame | "The file has duplicate USNs" not "You entered duplicates" |

**Acronyms:** define at first use in a page via tooltip/help: CIE, CO, PO, PSO, CES, SEE.

**Number formatting**

| Value | Format |
|---|---|
| Marks | Up to 2 decimals, trailing zeros optional but consistent per table |
| Percentage | 2 decimals + `%`; source rounding shown in trace |
| Attainment level | Integer `0–3` with label ("Level 2") |
| Counts | Integer with thousands separator |
| Dates | Institution locale; include timezone on audit/timestamps |
| USN | Uppercase, monospace optional, no wrapping |

---

## 7. Accessibility (WCAG 2.1 AA)

| Area | Requirement |
|---|---|
| Contrast | 4.5:1 normal text; 3:1 large text and UI boundaries |
| Keyboard | All interactive elements reachable; visible focus ring; no keyboard traps |
| Grid | Arrow-key navigation; screen-reader row/column context; announce save/errors |
| Forms | Programmatic labels; required indicated in text; errors linked and announced |
| Images/icons | Decorative icons `aria-hidden`; meaningful icons have labels |
| Charts | Text/table alternative; patterns or labels, not colour alone |
| Motion | Respect `prefers-reduced-motion`; no essential animation |
| Zoom | Usable at 200% without loss of content |
| Language | `lang` set; acronyms expanded |
| Timeouts | Warn before session expiry; preserve drafts where feasible |
| Touch | Targets ≥ 40px (44px preferred) |

**Testing:** automated axe checks plus manual keyboard and screen-reader passes (NVDA/VoiceOver) for critical flows (login, marks grid, review).

---

## 8. Responsive Design

| Surface | Priority | Behaviour |
|---|---|---|
| Marks entry | Desktop/tablet | Full grid; sticky IDs; horizontal scroll; mobile read-only |
| Dashboards | All | Cards stack; charts resize; tables scroll |
| Assessments | Desktop | Stepper stacked on tablet; read-only on mobile |
| Reports | All | Fit width; print layout |
| Survey (student) | Mobile-first | Single column; large rating targets |
| Admin | Desktop-first | Tables scroll; drawers full-width on mobile |

**Rules:** no horizontal page scroll; only data grids/tables may scroll horizontally. Use responsive tables or cards, not tiny text.

---

## 9. Reusable Component Inventory

`[PROPOSED]` component names for the frontend architecture:

**Layout**
`AppShell`, `Sidebar`, `SidebarGroup`, `Header`, `Breadcrumbs`, `PageHeader`, `ContextChip`, `ContentContainer`, `AuthLayout`, `PrintLayout`

**Data display**
`DataTable`, `ColumnHeader`, `Pagination`, `EmptyState`, `SkeletonTable`, `DescriptionList`, `KpiCard`, `StatusBadge`, `ProgressBar`, `TargetBar`, `Timeline`, `DiffViewer`, `AuditTrail`

**Forms**
`FormField`, `TextInput`, `NumberInput`, `Select`, `Combobox`, `DatePicker`, `Toggle`, `CheckboxGroup`, `RadioGroup`, `Textarea`, `FileDropzone`, `FormErrorSummary`, `UnsavedChangesGuard`, `StickyFormBar`

**Feedback**
`Alert`, `Banner`, `Toast`, `InlineError`, `ConfirmDialog`, `LoadingButton`, `Spinner`, `ErrorState`, `PermissionDenied`

**Navigation**
`Tabs`, `RoutedTabs`, `Stepper`, `DropdownMenu`, `Tooltip`, `Popover`, `NotificationBell`

**Domain**
`MarksGrid`, `MarksCell`, `ValidationLegend`, `CoMappingMatrix`, `PoMappingMatrix`, `CoAttainmentTable`, `SurveyBuilder`, `RatingScale`, `RatingDistributionChart`, `CalculationRunBadge`, `CalculationTraceDrawer`, `ImportWizard`, `ReviewPanel`, `ActionPlanTable`

**Charts**
`BarChart`, `StackedBarChart`, `Heatmap`, `Histogram`, `TrendChart`, `ChartDataTable`

---

## 10. Design Consistency Rules

1. Use the shared component library; do not fork styles per page.
2. Status colours and labels come from one mapping.
3. Every table uses the same pagination/empty/loading pattern.
4. Every destructive action uses the same confirmation pattern.
5. Every form uses the same label/error/help layout.
6. Every result screen shows calculation version + timestamp.
7. Every report uses the shared print header/footer.
8. New components require documentation and accessibility review.

---

## 11. Open Design Decisions

| ID | Decision | Status |
|---|---|---|
| DD-01 | Final brand colours and logo | Pending institution |
| DD-02 | Component library (Tailwind-based vs MUI) | Pending frontend ADR |
| DD-03 | Chart library | Pending frontend ADR |
| DD-04 | Dark mode | Not planned for first release |
| DD-05 | Density default for marks grid | Pending usability test |
| DD-06 | Institution-specific report branding | Pending |
| DD-07 | Mobile scope for faculty | Pending OQ-11/UX study |
| DD-08 | Font licensing (Inter vs system) | Pending |

---

## 12. Document Control

| Version | Date | Change |
|---|---|---|
| 1.0 | 2026-12-06 | Initial proposed design system. |
