export type UserRole = 'FACULTY' | 'HOD' | 'ADMIN';

export interface AuthUser {
  id: string;
  username: string;
  fullName: string;
  email: string;
  role: UserRole;
  departmentCode?: string;
  departmentName?: string;
  designation?: string;
}

export interface LoginRequest {
  username: string;
  password: string;
  role: UserRole;
}

export interface LoginResponse {
  token?: string;
  user: AuthUser;
}

export interface AcademicYearOption {
  id: string;
  label: string;
  isCurrent: boolean;
}

export interface SemesterOption {
  id: string;
  label: string;
  number: number;
}

export type CourseStatus = 'ACTIVE' | 'REVIEW_PENDING' | 'LOCKED' | 'DRAFT';

export interface CourseSummary {
  id: string;
  code: string;
  title: string;
  department: string;
  semester: string;
  section: string;
  facultyName: string;
  studentCount: number;
  cieCompletedCount: number;
  cieTotalCount: number;
  surveyResponseRate: number;
  finalCoAttainment: number;
  targetAttainment: number;
  status: CourseStatus;
  missingMarksAlerts: number;
  calculationVersion: string;
  lastCalculatedAt: string;
}

export interface CoAttainmentMetric {
  coCode: string;
  label: string;
  formativeLevel: number;
  summativeLevel: number;
  directAttainment: number;
  indirectAttainment: number;
  finalAttainment: number;
  targetLevel: number;
  studentsMeetingTargetPct: number;
}

export interface ActionPlanSummary {
  id: string;
  courseCode: string;
  courseTitle: string;
  facultyName: string;
  coCode: string;
  gap: number;
  target: number;
  observed: number;
  status: 'DRAFT' | 'SUBMITTED' | 'APPROVED' | 'REVISION_REQUESTED';
  dueDate: string;
  proposedAction: string;
}

export interface DepartmentAuditSummary {
  id: string;
  code: string;
  name: string;
  hodName: string;
  facultyCount: number;
  activeCourses: number;
  avgCoAttainment: number;
  pendingApprovals: number;
}

export interface SystemActivityItem {
  id: string;
  actor: string;
  role: UserRole;
  action: string;
  target: string;
  timestamp: string;
  category: 'CALCULATION' | 'IMPORT' | 'APPROVAL' | 'CONFIG';
}

export interface DashboardAlert {
  id: string;
  severity: 'amber' | 'violet' | 'turquoise' | 'danger';
  title: string;
  description: string;
  courseCode?: string;
  actionLabel?: string;
  actionPath?: string;
}

export interface DashboardPayload {
  role: UserRole;
  academicYears: AcademicYearOption[];
  semesters: SemesterOption[];
  courses: CourseSummary[];
  coAttainmentSeries: CoAttainmentMetric[];
  actionPlans: ActionPlanSummary[];
  departments: DepartmentAuditSummary[];
  recentActivity: SystemActivityItem[];
  alerts: DashboardAlert[];
  isMockData: boolean;
}
