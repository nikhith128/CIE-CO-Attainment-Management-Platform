import type { LucideIcon } from 'lucide-react';
import {
  BarChart3,
  BookOpen,
  ClipboardCheck,
  FileSpreadsheet,
  FileText,
  GitCompareArrows,
  Grid3X3,
  LayoutDashboard,
  MessageSquareQuote,
  Network,
  Settings,
  Target,
  Users,
} from 'lucide-react';
import type { UserRole } from '../api/types';

export interface NavItemConfig {
  id: string;
  label: string;
  path: string;
  icon: LucideIcon;
  section: 'Overview' | 'Assessment Flow' | 'Attainment & Governance';
  roles: UserRole[];
  badge?: string;
}

export const NAV_ITEMS: NavItemConfig[] = [
  {
    id: 'dashboard',
    label: 'Dashboard',
    path: '/dashboard',
    icon: LayoutDashboard,
    section: 'Overview',
    roles: ['FACULTY', 'HOD', 'ADMIN'],
  },
  {
    id: 'courses',
    label: 'Courses',
    path: '/courses',
    icon: BookOpen,
    section: 'Overview',
    roles: ['FACULTY', 'HOD', 'ADMIN'],
  },
  {
    id: 'students',
    label: 'Students',
    path: '/students',
    icon: Users,
    section: 'Overview',
    roles: ['FACULTY', 'HOD', 'ADMIN'],
  },
  {
    id: 'assessments',
    label: 'Assessments',
    path: '/assessments',
    icon: ClipboardCheck,
    section: 'Assessment Flow',
    roles: ['FACULTY', 'HOD'],
  },
  {
    id: 'marks',
    label: 'Marks Entry',
    path: '/marks',
    icon: Grid3X3,
    section: 'Assessment Flow',
    roles: ['FACULTY', 'HOD'],
  },
  {
    id: 'co-mapping',
    label: 'CO Mapping',
    path: '/co-mapping',
    icon: GitCompareArrows,
    section: 'Assessment Flow',
    roles: ['FACULTY', 'HOD'],
  },
  {
    id: 'survey',
    label: 'CES Survey',
    path: '/survey',
    icon: MessageSquareQuote,
    section: 'Assessment Flow',
    roles: ['FACULTY', 'HOD'],
  },
  {
    id: 'attainment',
    label: 'CO Attainment',
    path: '/attainment',
    icon: BarChart3,
    section: 'Attainment & Governance',
    roles: ['FACULTY', 'HOD', 'ADMIN'],
  },
  {
    id: 'po-pso',
    label: 'PO / PSO',
    path: '/po-pso',
    icon: Network,
    section: 'Attainment & Governance',
    roles: ['FACULTY', 'HOD', 'ADMIN'],
  },
  {
    id: 'reports',
    label: 'Reports & Export',
    path: '/reports',
    icon: FileText,
    section: 'Attainment & Governance',
    roles: ['FACULTY', 'HOD', 'ADMIN'],
  },
  {
    id: 'action-plans',
    label: 'Action Plans',
    path: '/action-plans',
    icon: Target,
    section: 'Attainment & Governance',
    roles: ['FACULTY', 'HOD', 'ADMIN'],
    badge: '2',
  },
  {
    id: 'import-export',
    label: 'Import / Export',
    path: '/import-export',
    icon: FileSpreadsheet,
    section: 'Attainment & Governance',
    roles: ['FACULTY', 'HOD', 'ADMIN'],
  },
  {
    id: 'settings',
    label: 'Configuration',
    path: '/settings',
    icon: Settings,
    section: 'Attainment & Governance',
    roles: ['HOD', 'ADMIN'],
  },
];

export const ROUTE_TITLES: Record<string, { title: string; subtitle: string }> = {
  '/dashboard': {
    title: 'Academic Attainment Dashboard',
    subtitle: 'Real-time overview of CIE completion, CO attainment & action plans',
  },
  '/courses': {
    title: 'Course Workspace',
    subtitle: 'Manage assigned courses, CO definitions, and section rosters',
  },
  '/students': {
    title: 'Student Roster',
    subtitle: 'USN-indexed enrollments, cohort reconciliation & status',
  },
  '/assessments': {
    title: 'Assessment Builder',
    subtitle: 'Configure CIE-I/II/III question bundles, choice groups & max marks',
  },
  '/marks': {
    title: 'CIE Marks & Attendance Grid',
    subtitle: 'Spreadsheet-fast entry with missing-vs-zero validation',
  },
  '/co-mapping': {
    title: 'Question-to-CO Mapping',
    subtitle: 'Align assessment subquestions with CO1–CO6 coverage',
  },
  '/survey': {
    title: 'Course End Survey (CES)',
    subtitle: 'Collect indirect attainment ratings & response analytics',
  },
  '/attainment': {
    title: 'CO Attainment Analytics',
    subtitle: 'Formative, summative, direct, indirect & combined CO levels',
  },
  '/po-pso': {
    title: 'PO & PSO Attainment Matrix',
    subtitle: 'Weighted CO–PO/PSO contributions and attained grades',
  },
  '/reports': {
    title: 'Reports & Snapshots',
    subtitle: 'Individual student reports, attainment matrices & PDF/XLSX exports',
  },
  '/action-plans': {
    title: 'Action Plans & Review',
    subtitle: 'Close attainment gaps with HOD-approved quality interventions',
  },
  '/import-export': {
    title: 'Excel Import / Export Center',
    subtitle: 'Apache POI template validation, preview & report generation',
  },
  '/settings': {
    title: 'Policy & Threshold Configuration',
    subtitle: 'Versioned calculation weights, target levels & institutional calendar',
  },
};
