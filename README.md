# CIE & CO Attainment Management Platform

Web-based Course Assessment, CIE Marks Management, Course Outcome (CO) Attainment, Programme Outcome (PO) / Programme Specific Outcome (PSO) reporting, Course End Survey (CES), and Action Plan platform.

Designed to replace manual spreadsheet workflows (modeled on `1BCS302-OOPJ.xlsx`) with a single source of truth, a deterministic calculation engine, and Excel import/export support.

## Documentation

- [Requirements & Architecture Blueprint](docs/CIE_CO_Attainment_Platform_Specification.pdf)

## Recommended Tech Stack

- **Frontend:** React + TypeScript
- **Backend:** Java 21+ / Spring Boot (REST API)
- **Database:** PostgreSQL
- **Excel I/O:** Apache POI (import/export bridge; calculations run in the Java calculation service)
- **PDF Export:** PDFBox / OpenPDF

## Repository Structure

```text
├── docs/                                  # Specification blueprint and architecture docs
│   ├── api/                               # OpenAPI contract (openapi.yaml)
│   ├── decisions/                         # Decision log for open questions
│   └── CIE_CO_Attainment_Platform_Specification.pdf
├── backend/
│   └── src/
│       ├── main/
│       │   ├── java/com/cie/attainment/
│       │   │   ├── actionplan/            # Gap detection, action plans & reviewer workflow
│       │   │   ├── assessment/            # CIE templates, questions, choice groups & CO mapping
│       │   │   ├── attainment/            # CO attainment and PO/PSO attainment results
│       │   │   ├── audit/                 # Audit trail & change history
│       │   │   ├── auth/                  # Authentication, RBAC & course-level scope
│       │   │   ├── calculation/           # Deterministic BigDecimal + ROUNDUP calculation engine
│       │   │   ├── common/                # Shared configuration, errors & utilities
│       │   │   ├── configuration/         # Thresholds, weights & calculation policy versions
│       │   │   ├── course/                # Courses, COs, PO/PSOs & mapping matrix
│       │   │   ├── excel/                 # Apache POI import/export bridge
│       │   │   ├── institution/           # Institution, departments & academic calendar
│       │   │   ├── jobs/                  # Background jobs for imports & report generation
│       │   │   ├── marks/                 # Marks entry, validation & attendance
│       │   │   ├── notification/          # Notifications & alerts
│       │   │   ├── reporting/             # PDF/XLSX/CSV reports & report snapshots
│       │   │   ├── storage/               # Storage for exports & uploaded source files
│       │   │   ├── student/               # Student roster & enrollments
│       │   │   └── survey/                # Course End Survey (CES) & indirect attainment
│       │   └── resources/
│       │       ├── db/migration/          # Database schema migrations
│       │       └── templates/             # Report & Excel templates
│       └── test/
│           ├── java/com/cie/attainment/
│           │   ├── calculation/           # Excel-parity & boundary unit tests
│           │   └── excel/                 # POI import/export tests
│           └── resources/
│               └── reference-datasets/    # Workbook parity test datasets
├── frontend/
│   ├── public/
│   └── src/
│       ├── api/                           # REST API client & shared types
│       ├── components/                    # Reusable UI components
│       ├── features/
│       │   ├── action-plans/              # Action plan drafts & approval workflow
│       │   ├── assessments/               # Assessment builder & CO mapping
│       │   ├── attainment/                # CO attainment & PO/PSO dashboards
│       │   ├── auth/                      # Login & role guards
│       │   ├── configuration/             # Policy, thresholds & weights configuration
│       │   ├── courses/                   # Course workspace & configuration
│       │   ├── dashboard/                 # Faculty & HOD dashboards
│       │   ├── marks/                     # Spreadsheet-like marks-entry grid & attendance
│       │   ├── reports/                   # Student reports & export center
│       │   ├── students/                  # Student roster & bulk import
│       │   └── survey/                    # CES survey builder & analytics
│       ├── layouts/                       # Persistent sidebar layout
│       └── utils/                         # Formatting & validation helpers
└── infra/
    ├── ci/                                # CI/CD pipeline files
    └── docker/                            # Containerization & local PostgreSQL setup
```

## Build Order (from Blueprint Section 30)

1. Reconcile open workbook policy decisions (roster cohorts, `#REF!` rows, CO count, CES Q6 rule, PO/PSO policy).
2. Build and unit-test the Java calculation engine against reference datasets for Excel parity.
3. Implement core data model, PostgreSQL migrations, Apache POI import/export, marks grid, and RBAC.
4. Connect calculations to student reports, CO/PO/PSO attainment dashboards, surveys, and action plans.
