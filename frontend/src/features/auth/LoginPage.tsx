import { useState, type FormEvent } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import {
  AlertCircle,
  ArrowRight,
  BarChart3,
  Building2,
  Eye,
  EyeOff,
  GraduationCap,
  Lock,
  ShieldCheck,
  Sparkles,
  User,
} from 'lucide-react';
import { getDemoAccountHint } from '../../api/authApi';
import { ApiError, USE_MOCK_API } from '../../api/client';
import type { UserRole } from '../../api/types';
import { useAuth } from './useAuth';
import './LoginPage.css';

interface RoleMeta {
  role: UserRole;
  label: string;
  scopeSummary: string;
  placeholder: string;
}

const ROLE_OPTIONS: RoleMeta[] = [
  {
    role: 'FACULTY',
    label: 'Faculty',
    scopeSummary: 'Assigned courses, CIE marks entry, CO mapping & attainment',
    placeholder: 'e.g. ananya.sharma',
  },
  {
    role: 'HOD',
    label: 'HOD',
    scopeSummary: 'Department oversight, report approvals & action plan review',
    placeholder: 'e.g. rajesh.kulkarni',
  },
  {
    role: 'ADMIN',
    label: 'Admin',
    scopeSummary: 'Institution setup, academic calendar, policies & RBAC',
    placeholder: 'e.g. iqac.admin',
  },
];

export function LoginPage() {
  const { signIn } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();

  const [selectedRole, setSelectedRole] = useState<UserRole>('FACULTY');
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  const activeRoleMeta =
    ROLE_OPTIONS.find((item) => item.role === selectedRole) ?? ROLE_OPTIONS[0];
  const demoHint = getDemoAccountHint(selectedRole);

  const redirectTo =
    (location.state as { from?: { pathname?: string } } | null)?.from?.pathname || '/dashboard';

  function handleRoleChange(role: UserRole) {
    setSelectedRole(role);
    setErrorMessage(null);
  }

  function handleFillDemo() {
    setUsername(demoHint.username);
    setPassword('Aurora@2026');
    setErrorMessage(null);
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setErrorMessage(null);

    if (!username.trim()) {
      setErrorMessage('Please enter your institutional username or email.');
      return;
    }
    if (!password.trim()) {
      setErrorMessage('Please enter your password.');
      return;
    }

    setIsSubmitting(true);
    try {
      await signIn({
        username: username.trim(),
        password,
        role: selectedRole,
      });
      navigate(redirectTo, { replace: true });
    } catch (error) {
      if (error instanceof ApiError) {
        setErrorMessage(error.message);
      } else {
        setErrorMessage('Unable to sign in. Verify your credentials or backend connection.');
      }
    } finally {
      setIsSubmitting(false);
    }
  }

  return (
    <div className="login-page">
      <div className="login-aurora-orb login-aurora-orb--violet" aria-hidden="true" />
      <div className="login-aurora-orb login-aurora-orb--turquoise" aria-hidden="true" />
      <div className="login-aurora-orb login-aurora-orb--amber" aria-hidden="true" />

      <section className="login-hero" aria-label="Platform overview">
        <div className="login-brand">
          <div className="login-brand__mark" aria-hidden="true">
            <GraduationCap size={24} strokeWidth={2.2} />
          </div>
          <div className="login-brand__text">
            <span className="login-brand__title">CIE–CO Attainment Platform</span>
            <span className="login-brand__subtitle">Outcome-Based Education Suite</span>
          </div>
        </div>

        <div className="login-hero__body">
          <div className="login-hero__eyebrow">
            <Sparkles size={14} />
            <span>Single Source of Truth for Academic Quality</span>
          </div>

          <h1 className="login-hero__heading">
            Precision{' '}
            <span className="login-hero__heading-accent">CIE Marks &amp; CO/PO Attainment</span>{' '}
            Without Spreadsheet Drift.
          </h1>

          <p className="login-hero__desc">
            Enter assessment marks once, run deterministic attainment calculations, monitor Course End
            Surveys, and close the quality loop with traceable HOD-reviewed action plans.
          </p>
        </div>

        <div className="login-pillars">
          <div className="login-pillar">
            <div className="login-pillar__icon login-pillar__icon--violet">
              <BarChart3 size={17} />
            </div>
            <div className="login-pillar__title">CO &amp; PO Analytics</div>
            <p className="login-pillar__text">
              Formative, summative, direct &amp; CES indirect attainment in real time.
            </p>
          </div>

          <div className="login-pillar">
            <div className="login-pillar__icon login-pillar__icon--turquoise">
              <ShieldCheck size={17} />
            </div>
            <div className="login-pillar__title">Role-Scoped RBAC</div>
            <p className="login-pillar__text">
              Dedicated workflows for Course Faculty, HOD Reviewers, and Admins.
            </p>
          </div>

          <div className="login-pillar">
            <div className="login-pillar__icon login-pillar__icon--amber">
              <Building2 size={17} />
            </div>
            <div className="login-pillar__title">Audit &amp; Snapshots</div>
            <p className="login-pillar__text">
              Versioned policy thresholds, locked reports, and Excel POI bridge.
            </p>
          </div>
        </div>
      </section>

      <main className="login-panel">
        <div className="login-card">
          <div className="login-card__header">
            <h2 className="login-card__title">Sign in to workspace</h2>
            <p className="login-card__subtitle">
              Select your institutional role to continue
            </p>
          </div>

          <div className="role-tabs" role="tablist" aria-label="Select user role">
            {ROLE_OPTIONS.map((option) => {
              const isActive = option.role === selectedRole;
              return (
                <button
                  key={option.role}
                  type="button"
                  role="tab"
                  aria-selected={isActive}
                  className={`role-tab ${isActive ? 'role-tab--active' : ''}`}
                  onClick={() => handleRoleChange(option.role)}
                >
                  {option.role === 'FACULTY' && <GraduationCap size={15} />}
                  {option.role === 'HOD' && <Building2 size={15} />}
                  {option.role === 'ADMIN' && <ShieldCheck size={15} />}
                  <span>{option.label}</span>
                </button>
              );
            })}
          </div>

          <div className="role-scope-banner">
            <span>{activeRoleMeta.scopeSummary}</span>
          </div>

          <form className="login-form" onSubmit={handleSubmit} noValidate>
            <div className="form-field">
              <label className="form-label" htmlFor="login-username">
                Institutional Username or Email
              </label>
              <div className="input-wrapper">
                <User size={17} className="input-icon" aria-hidden="true" />
                <input
                  id="login-username"
                  type="text"
                  autoComplete="username"
                  className="form-input"
                  placeholder={activeRoleMeta.placeholder}
                  value={username}
                  onChange={(e) => setUsername(e.target.value)}
                />
              </div>
            </div>

            <div className="form-field">
              <label className="form-label" htmlFor="login-password">
                Password
              </label>
              <div className="input-wrapper">
                <Lock size={17} className="input-icon" aria-hidden="true" />
                <input
                  id="login-password"
                  type={showPassword ? 'text' : 'password'}
                  autoComplete="current-password"
                  className="form-input"
                  placeholder="Enter your password"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                />
                <button
                  type="button"
                  className="input-action"
                  onClick={() => setShowPassword((prev) => !prev)}
                  aria-label={showPassword ? 'Hide password' : 'Show password'}
                >
                  {showPassword ? <EyeOff size={17} /> : <Eye size={17} />}
                </button>
              </div>
            </div>

            {errorMessage && (
              <div className="login-error" role="alert">
                <AlertCircle size={17} style={{ flexShrink: 0, marginTop: 1 }} />
                <span>{errorMessage}</span>
              </div>
            )}

            <button type="submit" className="login-submit" disabled={isSubmitting}>
              <span>{isSubmitting ? 'Signing in…' : `Sign in as ${activeRoleMeta.label}`}</span>
              {!isSubmitting && <ArrowRight size={17} />}
            </button>
          </form>

          {USE_MOCK_API && (
            <div className="demo-box">
              <div className="demo-box__text">
                <strong>Preview Mode</strong> (backend not connected): test{' '}
                <span className="demo-box__code">{demoHint.username}</span> ({demoHint.department})
              </div>
              <button type="button" className="demo-fill-btn" onClick={handleFillDemo}>
                Fill Demo
              </button>
            </div>
          )}

          <p className="login-footer-note">
            Protected by institutional RBAC • Spring Boot REST Integration Ready
          </p>
        </div>
      </main>
    </div>
  );
}
