/**
 * REST endpoints documented in Section 19 ("API Design (Proposed REST)")
 * of docs/CIE_CO_Attainment_Platform_Specification.pdf.
 *
 * NOTE: Backend controllers are not yet implemented in `backend/`.
 * Update these paths only to match confirmed Spring Boot controller mappings
 * or the generated OpenAPI spec (`docs/api/openapi.yaml`).
 */
export const API_ENDPOINTS = {
  auth: {
    login: '/api/auth/login',
    logout: '/api/auth/logout',
    me: '/api/me',
  },
  academic: {
    academicYears: '/api/academic-years',
    semesters: '/api/semesters',
    departments: '/api/departments',
    courses: '/api/courses',
    courseCos: (courseId: string) => `/api/courses/${encodeURIComponent(courseId)}/cos`,
    courseStudents: (courseId: string) => `/api/courses/${encodeURIComponent(courseId)}/students`,
  },
  assessments: {
    byCourse: (courseId: string) => `/api/courses/${encodeURIComponent(courseId)}/assessments`,
    byId: (assessmentId: string) => `/api/assessments/${encodeURIComponent(assessmentId)}`,
    submit: (assessmentId: string) => `/api/assessments/${encodeURIComponent(assessmentId)}/submit`,
    lock: (assessmentId: string) => `/api/assessments/${encodeURIComponent(assessmentId)}/lock`,
  },
  attainment: {
    recalculate: (courseId: string) => `/api/courses/${encodeURIComponent(courseId)}/calculations`,
    coAttainment: (courseId: string) => `/api/courses/${encodeURIComponent(courseId)}/co-attainment`,
    poAttainment: (courseId: string) => `/api/courses/${encodeURIComponent(courseId)}/po-attainment`,
  },
  actionPlans: {
    byCourse: (courseId: string) => `/api/courses/${encodeURIComponent(courseId)}/action-plans`,
    review: (planId: string) => `/api/action-plans/${encodeURIComponent(planId)}/review`,
  },
} as const;
