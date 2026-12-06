import { apiRequest, USE_MOCK_API } from './client';
import { API_ENDPOINTS } from './endpoints';
import type {
  AcademicYearOption,
  ActionPlanSummary,
  CoAttainmentMetric,
  CourseSummary,
  DashboardAlert,
  DashboardPayload,
  DepartmentAuditSummary,
  SemesterOption,
  SystemActivityItem,
  UserRole,
} from './types';

const MOCK_ACADEMIC_YEARS: AcademicYearOption[] = [
  { id: 'ay-2025-26', label: '2025–26', isCurrent: true },
  { id: 'ay-2024-25', label: '2024–25', isCurrent: false },
];

const MOCK_SEMESTERS: SemesterOption[] = [
  { id: 'sem-3', label: 'Semester III', number: 3 },
  { id: 'sem-5', label: 'Semester V', number: 5 },
  { id: 'sem-7', label: 'Semester VII', number: 7 },
];

const MOCK_COURSES: CourseSummary[] = [
  {
    id: 'crs-1bcs302',
    code: '1BCS302',
    title: 'Object Oriented Programming with Java',
    department: 'CSE',
    semester: 'Semester III',
    section: 'A',
    facultyName: 'Dr. Ananya Sharma',
    studentCount: 64,
    cieCompletedCount: 3,
    cieTotalCount: 3,
    surveyResponseRate: 92,
    finalCoAttainment: 2.64,
    targetAttainment: 2.2,
    status: 'ACTIVE',
    missingMarksAlerts: 0,
    calculationVersion: 'v2.4.1',
    lastCalculatedAt: '12 mins ago',
  },
  {
    id: 'crs-1bcs304',
    code: '1BCS304',
    title: 'Data Structures & Algorithms',
    department: 'CSE',
    semester: 'Semester III',
    section: 'B',
    facultyName: 'Dr. Ananya Sharma',
    studentCount: 62,
    cieCompletedCount: 2,
    cieTotalCount: 3,
    surveyResponseRate: 76,
    finalCoAttainment: 2.12,
    targetAttainment: 2.2,
    status: 'REVIEW_PENDING',
    missingMarksAlerts: 4,
    calculationVersion: 'v2.4.1',
    lastCalculatedAt: '1 hour ago',
  },
  {
    id: 'crs-1bcs501',
    code: '1BCS501',
    title: 'Database Management Systems',
    department: 'CSE',
    semester: 'Semester V',
    section: 'A',
    facultyName: 'Prof. Vikram Menon',
    studentCount: 60,
    cieCompletedCount: 3,
    cieTotalCount: 3,
    surveyResponseRate: 95,
    finalCoAttainment: 2.78,
    targetAttainment: 2.2,
    status: 'LOCKED',
    missingMarksAlerts: 0,
    calculationVersion: 'v2.4.1',
    lastCalculatedAt: 'Yesterday',
  },
  {
    id: 'crs-1bcs503',
    code: '1BCS503',
    title: 'Operating Systems & Architecture',
    department: 'CSE',
    semester: 'Semester V',
    section: 'B',
    facultyName: 'Prof. Sneha Iyer',
    studentCount: 58,
    cieCompletedCount: 2,
    cieTotalCount: 3,
    surveyResponseRate: 68,
    finalCoAttainment: 1.94,
    targetAttainment: 2.2,
    status: 'REVIEW_PENDING',
    missingMarksAlerts: 7,
    calculationVersion: 'v2.4.1',
    lastCalculatedAt: '3 hours ago',
  },
  {
    id: 'crs-1bcs702',
    code: '1BCS702',
    title: 'Cloud & Distributed Systems',
    department: 'CSE',
    semester: 'Semester VII',
    section: 'A',
    facultyName: 'Dr. Karthik Rao',
    studentCount: 54,
    cieCompletedCount: 3,
    cieTotalCount: 3,
    surveyResponseRate: 88,
    finalCoAttainment: 2.51,
    targetAttainment: 2.2,
    status: 'ACTIVE',
    missingMarksAlerts: 1,
    calculationVersion: 'v2.4.1',
    lastCalculatedAt: '2 days ago',
  },
];

const MOCK_CO_SERIES: CoAttainmentMetric[] = [
  {
    coCode: 'CO1',
    label: 'OOP Foundations & Classes',
    formativeLevel: 3,
    summativeLevel: 3,
    directAttainment: 3.0,
    indirectAttainment: 2.8,
    finalAttainment: 2.98,
    targetLevel: 2.2,
    studentsMeetingTargetPct: 86,
  },
  {
    coCode: 'CO2',
    label: 'Inheritance & Polymorphism',
    formativeLevel: 3,
    summativeLevel: 2,
    directAttainment: 2.5,
    indirectAttainment: 2.6,
    finalAttainment: 2.51,
    targetLevel: 2.2,
    studentsMeetingTargetPct: 79,
  },
  {
    coCode: 'CO3',
    label: 'Exception Handling & I/O',
    formativeLevel: 2,
    summativeLevel: 2,
    directAttainment: 2.0,
    indirectAttainment: 2.2,
    finalAttainment: 2.02,
    targetLevel: 2.2,
    studentsMeetingTargetPct: 62,
  },
  {
    coCode: 'CO4',
    label: 'Collections & Generics',
    formativeLevel: 3,
    summativeLevel: 2,
    directAttainment: 2.5,
    indirectAttainment: 2.7,
    finalAttainment: 2.52,
    targetLevel: 2.2,
    studentsMeetingTargetPct: 75,
  },
  {
    coCode: 'CO5',
    label: 'Multithreading & Concurrency',
    formativeLevel: 2,
    summativeLevel: 1,
    directAttainment: 1.5,
    indirectAttainment: 2.1,
    finalAttainment: 1.56,
    targetLevel: 2.2,
    studentsMeetingTargetPct: 54,
  },
  {
    coCode: 'CO6',
    label: 'Design Patterns & Mini Project',
    formativeLevel: 3,
    summativeLevel: 3,
    directAttainment: 3.0,
    indirectAttainment: 2.9,
    finalAttainment: 2.99,
    targetLevel: 2.2,
    studentsMeetingTargetPct: 89,
  },
];

const MOCK_ACTION_PLANS: ActionPlanSummary[] = [
  {
    id: 'ap-01',
    courseCode: '1BCS302',
    courseTitle: 'Object Oriented Programming with Java',
    facultyName: 'Dr. Ananya Sharma',
    coCode: 'CO5',
    gap: 0.64,
    target: 2.2,
    observed: 1.56,
    status: 'SUBMITTED',
    dueDate: '2026-12-18',
    proposedAction: 'Conduct two hands-on concurrency lab clinics and worked thread-safety problem sets.',
  },
  {
    id: 'ap-02',
    courseCode: '1BCS304',
    courseTitle: 'Data Structures & Algorithms',
    facultyName: 'Dr. Ananya Sharma',
    coCode: 'CO3',
    gap: 0.28,
    target: 2.2,
    observed: 1.92,
    status: 'DRAFT',
    dueDate: '2026-12-22',
    proposedAction: 'Schedule remedial tutorial on balanced AVL rotations and graph traversal complexity.',
  },
  {
    id: 'ap-03',
    courseCode: '1BCS503',
    courseTitle: 'Operating Systems & Architecture',
    facultyName: 'Prof. Sneha Iyer',
    coCode: 'CO4',
    gap: 0.45,
    target: 2.2,
    observed: 1.75,
    status: 'REVISION_REQUESTED',
    dueDate: '2026-12-15',
    proposedAction: 'Add virtual-memory page-replacement trace exercises and peer review quiz.',
  },
  {
    id: 'ap-04',
    courseCode: '1BCS501',
    courseTitle: 'Database Management Systems',
    facultyName: 'Prof. Vikram Menon',
    coCode: 'CO2',
    gap: 0.0,
    target: 2.2,
    observed: 2.78,
    status: 'APPROVED',
    dueDate: '2026-12-10',
    proposedAction: 'Target exceeded; retain SQL query optimization lab module for next cycle.',
  },
];

const MOCK_DEPARTMENTS: DepartmentAuditSummary[] = [
  {
    id: 'dept-cse',
    code: 'CSE',
    name: 'Computer Science & Engineering',
    hodName: 'Prof. Rajesh Kulkarni',
    facultyCount: 28,
    activeCourses: 18,
    avgCoAttainment: 2.54,
    pendingApprovals: 3,
  },
  {
    id: 'dept-ise',
    code: 'ISE',
    name: 'Information Science & Engineering',
    hodName: 'Dr. Kavitha Nair',
    facultyCount: 21,
    activeCourses: 14,
    avgCoAttainment: 2.41,
    pendingApprovals: 2,
  },
  {
    id: 'dept-ece',
    code: 'ECE',
    name: 'Electronics & Communication',
    hodName: 'Dr. Arvind Joshi',
    facultyCount: 25,
    activeCourses: 16,
    avgCoAttainment: 2.29,
    pendingApprovals: 5,
  },
  {
    id: 'dept-aiml',
    code: 'AIML',
    name: 'Artificial Intelligence & ML',
    hodName: 'Dr. Neha Verma',
    facultyCount: 16,
    activeCourses: 12,
    avgCoAttainment: 2.62,
    pendingApprovals: 1,
  },
];

const MOCK_ACTIVITY: SystemActivityItem[] = [
  {
    id: 'act-1',
    actor: 'Dr. Ananya Sharma',
    role: 'FACULTY',
    action: 'Ran deterministic CO/PO calculation engine',
    target: '1BCS302 • Sec A (v2.4.1)',
    timestamp: '12 mins ago',
    category: 'CALCULATION',
  },
  {
    id: 'act-2',
    actor: 'Prof. Rajesh Kulkarni',
    role: 'HOD',
    action: 'Approved Course Attainment & Report Snapshot',
    target: '1BCS501 • DBMS',
    timestamp: '2 hours ago',
    category: 'APPROVAL',
  },
  {
    id: 'act-3',
    actor: 'Meera Deshmukh',
    role: 'ADMIN',
    action: 'Updated Academic Policy Thresholds (50/60/70)',
    target: 'AY 2025–26 Policy v2.4',
    timestamp: 'Yesterday',
    category: 'CONFIG',
  },
  {
    id: 'act-4',
    actor: 'Prof. Sneha Iyer',
    role: 'FACULTY',
    action: 'Imported CIE-II Marks Workbook (.xlsx)',
    target: '1BCS503 • 58 students validated',
    timestamp: '2 days ago',
    category: 'IMPORT',
  },
];

function buildAlertsForRole(role: UserRole): DashboardAlert[] {
  if (role === 'FACULTY') {
    return [
      {
        id: 'al-f1',
        severity: 'amber',
        title: 'CO5 below target in 1BCS302 (1.56 / 2.20)',
        description: 'Action Plan draft generated from CIE-II/III question evidence and ready for review.',
        courseCode: '1BCS302',
        actionLabel: 'Open Action Plans',
        actionPath: '/action-plans',
      },
      {
        id: 'al-f2',
        severity: 'danger',
        title: '4 missing CIE-III entries in 1BCS304',
        description: 'Confirm absent vs. not-entered status before locking formative attainment.',
        courseCode: '1BCS304',
        actionLabel: 'Review Marks Grid',
        actionPath: '/marks',
      },
      {
        id: 'al-f3',
        severity: 'turquoise',
        title: 'Course End Survey at 92% completion',
        description: '59 of 64 enrolled students submitted CES responses for 1BCS302.',
        courseCode: '1BCS302',
        actionLabel: 'View Survey Analytics',
        actionPath: '/survey',
      },
    ];
  }

  if (role === 'HOD') {
    return [
      {
        id: 'al-h1',
        severity: 'amber',
        title: '2 Action Plans awaiting HOD review',
        description: '1BCS302 (CO5 gap 0.64) and 1BCS503 revision require reviewer sign-off.',
        actionLabel: 'Review Action Plans',
        actionPath: '/action-plans',
      },
      {
        id: 'al-h2',
        severity: 'violet',
        title: 'CIE-III locking deadline in 3 days',
        description: '3 of 5 CSE courses have finalized all CIE assessments and CO mappings.',
        actionLabel: 'Inspect Courses',
        actionPath: '/courses',
      },
      {
        id: 'al-h3',
        severity: 'turquoise',
        title: 'Department average CO attainment at 2.40',
        description: 'Exceeds institutional benchmark of 2.20 across 298 enrolled students.',
        actionLabel: 'CO Attainment Matrix',
        actionPath: '/attainment',
      },
    ];
  }

  return [
    {
      id: 'al-a1',
      severity: 'violet',
      title: 'Policy v2.4.1 active across 4 departments',
      description: '50/50 formative-summative and 90/10 direct-indirect weights verified.',
      actionLabel: 'Policy Settings',
      actionPath: '/settings',
    },
    {
      id: 'al-a2',
      severity: 'amber',
      title: '11 pending HOD approvals institution-wide',
      description: 'ECE and CSE have action plans queued before semester report lock.',
      actionLabel: 'View Reports',
      actionPath: '/reports',
    },
    {
      id: 'al-a3',
      severity: 'turquoise',
      title: 'Deterministic calculation & Apache POI jobs healthy',
      description: 'Zero failed import jobs in the last 24 hours across 60 active courses.',
      actionLabel: 'Import / Export Center',
      actionPath: '/import-export',
    },
  ];
}

export async function fetchDashboardData(role: UserRole): Promise<DashboardPayload> {
  if (USE_MOCK_API) {
    await new Promise((resolve) => setTimeout(resolve, 260));
    const scopedCourses =
      role === 'FACULTY'
        ? MOCK_COURSES.filter((course) => course.facultyName === 'Dr. Ananya Sharma')
        : MOCK_COURSES;

    return {
      role,
      academicYears: MOCK_ACADEMIC_YEARS,
      semesters: MOCK_SEMESTERS,
      courses: scopedCourses,
      coAttainmentSeries: MOCK_CO_SERIES,
      actionPlans: MOCK_ACTION_PLANS,
      departments: MOCK_DEPARTMENTS,
      recentActivity: MOCK_ACTIVITY,
      alerts: buildAlertsForRole(role),
      isMockData: true,
    };
  }

  // Live REST composition using Section 19 blueprint endpoints only
  const [academicYears, semesters, courses, departments] = await Promise.all([
    apiRequest<AcademicYearOption[]>(API_ENDPOINTS.academic.academicYears).catch(() => []),
    apiRequest<SemesterOption[]>(API_ENDPOINTS.academic.semesters).catch(() => []),
    apiRequest<CourseSummary[]>(API_ENDPOINTS.academic.courses).catch(() => []),
    role === 'ADMIN'
      ? apiRequest<DepartmentAuditSummary[]>(API_ENDPOINTS.academic.departments).catch(() => [])
      : Promise.resolve([]),
  ]);

  const primaryCourseId = courses[0]?.id;
  const [coAttainmentSeries, actionPlans] = primaryCourseId
    ? await Promise.all([
        apiRequest<CoAttainmentMetric[]>(API_ENDPOINTS.attainment.coAttainment(primaryCourseId)).catch(() => []),
        apiRequest<ActionPlanSummary[]>(API_ENDPOINTS.actionPlans.byCourse(primaryCourseId)).catch(() => []),
      ])
    : [[], []];

  return {
    role,
    academicYears,
    semesters,
    courses,
    coAttainmentSeries,
    actionPlans,
    departments,
    recentActivity: [],
    alerts: [],
    isMockData: false,
  };
}
