# CIE & CO Attainment Management Platform

Web-based Course Assessment, CIE Marks Management, Course Outcome (CO) Attainment, Programme Outcome (PO) / Programme Specific Outcome (PSO) reporting, Course End Survey (CES), and Action Plan platform.

Designed to replace manual spreadsheet workflows (modeled on `1BCS302-OOPJ.xlsx`) with a single source of truth, a deterministic calculation engine, and Excel import/export support.

## Documentation

- [Requirements & Architecture Blueprint](docs/CIE_CO_Attainment_Platform_Specification.pdf) — official specification (authoritative)
- [Agent Operating Rules](AGENTS.md)
- [00 Project Status](docs/00-PROJECT-STATUS.md) — what is actually built so far
- [01 Project Overview](docs/01-PROJECT-OVERVIEW.md)
- [02 Requirements](docs/02-REQUIREMENTS.md)
- [03 Roles and Permissions](docs/03-USER-ROLES-AND-PERMISSIONS.md)
- [04 Page Structure](docs/04-PAGE-STRUCTURE.md)
- [05 User Workflow](docs/05-USER-WORKFLOW.md)
- [06 UI/UX Guidelines](docs/06-UI-UX-GUIDELINES.md)
- [07 Frontend Architecture](docs/07-FRONTEND-ARCHITECTURE.md)
- [08 Backend Architecture](docs/08-BACKEND-ARCHITECTURE.md)
- [09 Database Schema](docs/09-DATABASE-SCHEMA.md)
- [10 API Documentation](docs/10-API-DOCUMENTATION.md)
- [11 Calculation Logic](docs/11-CALCULATION-LOGIC.md)
- [12 Testing Strategy](docs/12-TESTING-STRATEGY.md)
- [13 Implementation Roadmap](docs/13-IMPLEMENTATION-ROADMAP.md)
- [14 Git Collaboration](docs/14-GIT-COLLABORATION.md)
- [15 Deployment Guide](docs/15-DEPLOYMENT-GUIDE.md)
- [16 Traceability Matrix](docs/16-TRACEABILITY-MATRIX.md)
- [Reference Status](reference/README.md)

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
│   ├── 01-…16-…                            # Numbered documentation set (see Documentation above)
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
