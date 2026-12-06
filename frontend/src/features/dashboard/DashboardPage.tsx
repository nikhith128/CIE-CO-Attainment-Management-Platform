import { useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Activity,
  AlertTriangle,
  Award,
  BookOpen,
  Building2,
  CheckCircle2,
  ClipboardCheck,
  RefreshCw,
  ShieldCheck,
  Users,
} from 'lucide-react';
import { fetchDashboardData } from '../../api/dashboardApi';
import type {
  ActionPlanSummary,
  CourseStatus,
  CourseSummary,
  DashboardPayload,
  DepartmentAuditSummary,
} from '../../api/types';
import { AttainmentRingChart } from '../../components/charts/AttainmentRingChart';
import { CoAttainmentChart } from '../../components/charts/CoAttainmentChart';
import { DataTable, type TableColumn } from '../../components/ui/DataTable';
import { GlassCard } from '../../components/ui/GlassCard';
import { StatCard } from '../../components/ui/StatCard';
import { StatusBadge, type BadgeTone } from '../../components/ui/StatusBadge';
import { useAuth } from '../auth/useAuth';
import './dashboard.css';

function mapCourseStatus(status: CourseStatus): { label: string; tone: BadgeTone } {
  switch (status) {
    case 'ACTIVE':
      return { label: 'Active', tone: 'turquoise' };
    case 'REVIEW_PENDING':
      return { label: 'Review Pending', tone: 'amber' };
    case 'LOCKED':
      return { label: 'Locked', tone: 'violet' };
    case 'DRAFT':
      return { label: 'Draft', tone: 'neutral' };
  }
}

function mapPlanStatus(status: ActionPlanSummary['status']): { label: string; tone: BadgeTone } {
  switch (status) {
    case 'APPROVED':
      return { label: 'Approved', tone: 'success' };
    case 'SUBMITTED':
      return { label: 'Submitted', tone: 'violet' };
    case 'REVISION_REQUESTED':
      return { label: 'Revision Requested', tone: 'danger' };
    case 'DRAFT':
      return { label: 'Draft', tone: 'amber' };
  }
}

export function DashboardPage() {
  const { user } = useAuth();
  const [payload, setPayload] = useState<DashboardPayload | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [selectedYear, setSelectedYear] = useState('ALL');
  const [selectedSemester, setSelectedSemester] = useState('ALL');
  const [refreshTick, setRefreshTick] = useState(0);

  const userRole = user?.role ?? 'FACULTY';

  useEffect(() => {
    let active = true;

    async function fetchLatest() {
      try {
        const data = await fetchDashboardData(userRole);
        if (active) {
          setPayload(data);
        }
      } finally {
        if (active) {
          setIsLoading(false);
        }
      }
    }

    void fetchLatest();
    return () => {
      active = false;
    };
  }, [userRole, refreshTick]);

  function handleRefresh() {
    setIsLoading(true);
    setRefreshTick((prev) => prev + 1);
  }

  const filteredCourses = useMemo(() => {
    if (!payload) return [];
    return payload.courses.filter((course) => {
      if (selectedSemester !== 'ALL' && course.semester !== selectedSemester) {
        return false;
      }
      return true;
    });
  }, [payload, selectedSemester]);

  const stats = useMemo(() => {
    const totalCourses = filteredCourses.length;
    const totalStudents = filteredCourses.reduce((acc, c) => acc + c.studentCount, 0);
    const totalCieDone = filteredCourses.reduce((acc, c) => acc + c.cieCompletedCount, 0);
    const totalCiePossible = filteredCourses.reduce((acc, c) => acc + c.cieTotalCount, 0);
    const cieCompletionPct =
      totalCiePossible > 0 ? Math.round((totalCieDone / totalCiePossible) * 100) : 0;
    const avgAttainment =
      totalCourses > 0
        ? (
            filteredCourses.reduce((acc, c) => acc + c.finalCoAttainment, 0) / totalCourses
          ).toFixed(2)
        : '0.00';
    const avgSurveyPct =
      totalCourses > 0
        ? Math.round(
            filteredCourses.reduce((acc, c) => acc + c.surveyResponseRate, 0) / totalCourses,
          )
        : 0;
    const pendingPlans =
      payload?.actionPlans.filter((p) => p.status !== 'APPROVED').length ?? 0;

    return {
      totalCourses,
      totalStudents,
      cieCompletionPct,
      avgAttainment,
      avgSurveyPct,
      pendingPlans,
    };
  }, [filteredCourses, payload?.actionPlans]);

  const courseColumns: TableColumn<CourseSummary>[] = [
    {
      key: 'course',
      header: 'Course',
      render: (row) => (
        <div className="course-cell">
          <span className="course-cell__code">
            {row.code} • Sec {row.section}
          </span>
          <span className="course-cell__title">{row.title}</span>
          <span className="course-cell__meta">
            {row.semester} • {row.facultyName}
          </span>
        </div>
      ),
    },
    {
      key: 'students',
      header: 'Students',
      align: 'center',
      render: (row) => <span className="tabular-nums">{row.studentCount}</span>,
    },
    {
      key: 'cie',
      header: 'CIE Progress',
      render: (row) => {
        const pct = Math.round((row.cieCompletedCount / row.cieTotalCount) * 100);
        return (
          <div className="mini-progress">
            <div className="mini-progress__track">
              <div className="mini-progress__fill" style={{ width: `${pct}%` }} />
            </div>
            <span className="tabular-nums" style={{ fontSize: '0.76rem' }}>
              {row.cieCompletedCount}/{row.cieTotalCount}
            </span>
          </div>
        );
      },
    },
    {
      key: 'survey',
      header: 'CES Rate',
      align: 'center',
      render: (row) => <span className="tabular-nums">{row.surveyResponseRate}%</span>,
    },
    {
      key: 'co',
      header: 'Final CO',
      align: 'center',
      render: (row) => {
        const meets = row.finalCoAttainment >= row.targetAttainment;
        return (
          <span
            className="tabular-nums"
            style={{
              fontWeight: 700,
              color: meets ? 'var(--accent-turquoise)' : 'var(--accent-amber-bright)',
            }}
          >
            {row.finalCoAttainment.toFixed(2)}
          </span>
        );
      },
    },
    {
      key: 'status',
      header: 'Status',
      render: (row) => {
        const mapped = mapCourseStatus(row.status);
        return <StatusBadge label={mapped.label} tone={mapped.tone} />;
      },
    },
  ];

  const actionPlanColumns: TableColumn<ActionPlanSummary>[] = [
    {
      key: 'course',
      header: 'Course / CO',
      render: (row) => (
        <div className="course-cell">
          <span className="course-cell__code">
            {row.courseCode} • {row.coCode}
          </span>
          <span className="course-cell__title">{row.proposedAction}</span>
        </div>
      ),
    },
    {
      key: 'gap',
      header: 'Gap',
      align: 'center',
      render: (row) => (
        <span
          className="tabular-nums"
          style={{
            fontWeight: 700,
            color: row.gap > 0 ? 'var(--accent-amber-bright)' : 'var(--accent-turquoise)',
          }}
        >
          {row.gap > 0 ? `-${row.gap.toFixed(2)}` : 'Met'}
        </span>
      ),
    },
    {
      key: 'due',
      header: 'Due Date',
      render: (row) => <span className="tabular-nums">{row.dueDate}</span>,
    },
    {
      key: 'status',
      header: 'Review State',
      render: (row) => {
        const mapped = mapPlanStatus(row.status);
        return <StatusBadge label={mapped.label} tone={mapped.tone} />;
      },
    },
  ];

  const departmentColumns: TableColumn<DepartmentAuditSummary>[] = [
    {
      key: 'dept',
      header: 'Department',
      render: (row) => (
        <div className="course-cell">
          <span className="course-cell__code">{row.code}</span>
          <span className="course-cell__title">{row.name}</span>
          <span className="course-cell__meta">HOD: {row.hodName}</span>
        </div>
      ),
    },
    {
      key: 'courses',
      header: 'Courses',
      align: 'center',
      render: (row) => <span className="tabular-nums">{row.activeCourses}</span>,
    },
    {
      key: 'attainment',
      header: 'Avg CO',
      align: 'center',
      render: (row) => (
        <span
          className="tabular-nums"
          style={{ fontWeight: 700, color: 'var(--accent-turquoise)' }}
        >
          {row.avgCoAttainment.toFixed(2)}
        </span>
      ),
    },
    {
      key: 'pending',
      header: 'Pending',
      align: 'center',
      render: (row) => (
        <StatusBadge
          label={`${row.pendingApprovals} queued`}
          tone={row.pendingApprovals > 3 ? 'amber' : 'violet'}
        />
      ),
    },
  ];

  if (isLoading || !payload || !user) {
    return (
      <div className="dashboard">
        <div className="skeleton-grid">
          <div className="skeleton-box" />
          <div className="skeleton-box" />
          <div className="skeleton-box" />
          <div className="skeleton-box" />
        </div>
        <div className="skeleton-box" style={{ height: 320 }} />
      </div>
    );
  }

  return (
    <div className="dashboard">
      <div className="dashboard__toolbar">
        <div className="dashboard__greeting">
          <h2 className="dashboard__greeting-title">
            Welcome back, {user.fullName}
          </h2>
          <p className="dashboard__greeting-sub">
            {user.role === 'FACULTY' &&
              'Manage your assigned courses, CIE marks entry, and CO1–CO6 attainment calculations.'}
            {user.role === 'HOD' &&
              `Review ${user.departmentCode ?? 'department'} course completion, approve attainment snapshots, and sign off action plans.`}
            {user.role === 'ADMIN' &&
              'Monitor institution-wide departments, academic policy versions, and calculation engine health.'}
          </p>
        </div>

        <div className="dashboard__filters">
          <select
            aria-label="Filter by academic year"
            className="aurora-select"
            value={selectedYear}
            onChange={(e) => setSelectedYear(e.target.value)}
          >
            <option value="ALL">AY 2025–26 (Current)</option>
            {payload.academicYears.map((ay) => (
              <option key={ay.id} value={ay.id}>
                AY {ay.label}
              </option>
            ))}
          </select>

          <select
            aria-label="Filter by semester"
            className="aurora-select"
            value={selectedSemester}
            onChange={(e) => setSelectedSemester(e.target.value)}
          >
            <option value="ALL">All Semesters</option>
            {payload.semesters.map((sem) => (
              <option key={sem.id} value={sem.label}>
                {sem.label}
              </option>
            ))}
          </select>

          <button
            type="button"
            className="aurora-btn aurora-btn--ghost"
            onClick={handleRefresh}
          >
            <RefreshCw size={15} />
            <span>Refresh</span>
          </button>
        </div>
      </div>

      {/* KPI Cards */}
      <section className="kpi-grid" aria-label="Key metrics">
        {user.role === 'ADMIN' ? (
          <>
            <StatCard
              label="Active Departments"
              value={payload.departments.length}
              hint="Configured with HOD & RBAC scopes"
              icon={Building2}
              accent="violet"
              delta="100% synced"
              deltaTone="positive"
            />
            <StatCard
              label="Monitored Courses"
              value={payload.departments.reduce((acc, d) => acc + d.activeCourses, 0)}
              hint="Across odd & even semester cohorts"
              icon={BookOpen}
              accent="turquoise"
              delta="AY 2025–26"
              deltaTone="neutral"
            />
            <StatCard
              label="Policy Version"
              value="v2.4.1"
              hint="50/50 Direct • 90/10 Combined • 50/60/70"
              icon={ShieldCheck}
              accent="emerald"
              delta="Verified"
              deltaTone="positive"
            />
            <StatCard
              label="Pending Approvals"
              value={payload.departments.reduce((acc, d) => acc + d.pendingApprovals, 0)}
              hint="Action plans & report locks queued"
              icon={AlertTriangle}
              accent="amber"
              delta="Needs review"
              deltaTone="warning"
            />
          </>
        ) : (
          <>
            <StatCard
              label={user.role === 'HOD' ? 'Department Courses' : 'Assigned Courses'}
              value={stats.totalCourses}
              hint={`${user.departmentCode ?? 'CSE'} • Active this term`}
              icon={BookOpen}
              accent="violet"
              delta="Policy v2.4.1"
              deltaTone="neutral"
            />
            <StatCard
              label="Enrolled Students"
              value={stats.totalStudents}
              hint="USN-verified across active sections"
              icon={Users}
              accent="turquoise"
              delta={`${stats.avgSurveyPct}% CES rate`}
              deltaTone="positive"
            />
            <StatCard
              label="CIE Completion"
              value={`${stats.cieCompletionPct}%`}
              hint="CIE-I, CIE-II & CIE-III assessments"
              icon={ClipboardCheck}
              accent="amber"
              delta={stats.pendingPlans > 0 ? `${stats.pendingPlans} plans open` : 'On track'}
              deltaTone={stats.pendingPlans > 0 ? 'warning' : 'positive'}
            />
            <StatCard
              label="Avg CO Attainment"
              value={stats.avgAttainment}
              hint="Target benchmark: 2.20 / 3.00"
              icon={Award}
              accent="emerald"
              delta={Number(stats.avgAttainment) >= 2.2 ? 'Above target' : 'Below target'}
              deltaTone={Number(stats.avgAttainment) >= 2.2 ? 'positive' : 'warning'}
            />
          </>
        )}
      </section>

      {/* Analytics Row */}
      <section className="dashboard-analytics-grid">
        <GlassCard
          title="CO Attainment Profile (CO1 – CO6)"
          subtitle="Direct vs. Final Combined Attainment against institutional target (2.20)"
          action={
            <Link to="/attainment" className="aurora-btn aurora-btn--ghost">
              Full Matrix
            </Link>
          }
        >
          <CoAttainmentChart data={payload.coAttainmentSeries} />
        </GlassCard>

        <GlassCard
          title="Cycle Readiness & Quality Pulse"
          subtitle="Formative marks, CES indirect collection & action plan closure"
        >
          <AttainmentRingChart
            centerPct={stats.cieCompletionPct}
            centerCaption="CIE Done"
            segments={[
              {
                label: 'CIE Assessments Entered',
                valuePct: stats.cieCompletionPct,
                color: 'linear-gradient(90deg, #8b5cf6, #a78bfa)',
              },
              {
                label: 'Course End Survey (CES)',
                valuePct: stats.avgSurveyPct,
                color: 'linear-gradient(90deg, #0d9488, #2dd4bf)',
              },
              {
                label: 'COs Meeting Target (≥ 2.20)',
                valuePct:
                  payload.coAttainmentSeries.length > 0
                    ? (payload.coAttainmentSeries.filter((c) => c.finalAttainment >= c.targetLevel)
                        .length /
                        payload.coAttainmentSeries.length) *
                      100
                    : 0,
                color: 'linear-gradient(90deg, #d97706, #fbbf24)',
              },
            ]}
          />
        </GlassCard>
      </section>

      {/* Courses / Departments Table */}
      {user.role === 'ADMIN' ? (
        <GlassCard
          title="Department Attainment & Approval Summary"
          subtitle="Institution-wide breakdown across departments"
          action={
            <Link to="/settings" className="aurora-btn aurora-btn--ghost">
              Policy Settings
            </Link>
          }
        >
          <DataTable
            columns={departmentColumns}
            rows={payload.departments}
            rowKey={(row) => row.id}
          />
        </GlassCard>
      ) : (
        <GlassCard
          title={user.role === 'HOD' ? 'Department Course Attainment Status' : 'My Course Workspaces'}
          subtitle="Click into Marks Entry or CO Attainment to recalculate and inspect student drill-downs"
          action={
            <Link to="/marks" className="aurora-btn aurora-btn--primary">
              Open Marks Grid
            </Link>
          }
        >
          <DataTable
            columns={courseColumns}
            rows={filteredCourses}
            rowKey={(row) => row.id}
          />
        </GlassCard>
      )}

      {/* Bottom Split: Action Plans & Priority Alerts / Audit Activity */}
      <section className="dashboard-bottom-grid">
        <GlassCard
          title="Action Plans & Gap Interventions"
          subtitle="Drafted from CO values below target and routed through HOD review"
          action={
            <Link to="/action-plans" className="aurora-btn aurora-btn--ghost">
              Manage Plans
            </Link>
          }
        >
          <DataTable
            columns={actionPlanColumns}
            rows={payload.actionPlans}
            rowKey={(row) => row.id}
          />
        </GlassCard>

        <GlassCard
          title={user.role === 'ADMIN' ? 'Recent Audit & Calculation Activity' : 'Priority Alerts'}
          subtitle={
            user.role === 'ADMIN'
              ? 'Traceable imports, calculations, and configuration updates'
              : 'Items requiring attention before locking reports'
          }
        >
          {user.role === 'ADMIN' ? (
            <div className="activity-list">
              {payload.recentActivity.map((item) => (
                <div key={item.id} className="activity-row">
                  <span className="activity-row__dot" aria-hidden="true" />
                  <div>
                    <div className="activity-row__title">
                      <strong>{item.actor}</strong> — {item.action}
                    </div>
                    <div className="activity-row__meta">
                      {item.target} • {item.timestamp}
                    </div>
                  </div>
                </div>
              ))}
            </div>
          ) : (
            <div className="alerts-stack">
              {payload.alerts.map((alert) => (
                <div key={alert.id} className={`alert-item alert-item--${alert.severity}`}>
                  <div>
                    <div className="alert-item__title">{alert.title}</div>
                    <p className="alert-item__desc">{alert.description}</p>
                  </div>
                  {alert.actionLabel && alert.actionPath && (
                    <Link to={alert.actionPath} className="alert-item__link">
                      {alert.actionLabel}
                    </Link>
                  )}
                </div>
              ))}
              {payload.alerts.length === 0 && (
                <div className="data-table__empty">
                  <CheckCircle2 size={18} style={{ marginRight: 6, verticalAlign: 'middle' }} />
                  All checks clear.
                </div>
              )}
            </div>
          )}

          <div
            style={{
              marginTop: 16,
              paddingTop: 12,
              borderTop: '1px solid var(--border-subtle)',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'space-between',
              fontSize: '0.76rem',
              color: 'var(--text-subtle)',
            }}
          >
            <span style={{ display: 'inline-flex', alignItems: 'center', gap: 6 }}>
              <Activity size={14} color="var(--accent-turquoise)" />
              Calculation Engine: Deterministic BigDecimal
            </span>
            <span className="tabular-nums">v2.4.1</span>
          </div>
        </GlassCard>
      </section>
    </div>
  );
}
