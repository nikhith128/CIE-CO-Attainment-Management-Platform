import { LogOut, Menu } from 'lucide-react';
import { USE_MOCK_API } from '../api/client';
import type { AuthUser } from '../api/types';

interface HeaderProps {
  title: string;
  subtitle: string;
  user: AuthUser;
  academicTermLabel: string;
  onOpenMobileMenu: () => void;
  onSignOut: () => void;
}

function getInitials(fullName: string): string {
  const parts = fullName.trim().split(/\s+/);
  const meaningful = parts.filter((part) => !part.endsWith('.'));
  const source = meaningful.length >= 2 ? meaningful : parts;
  return source
    .slice(0, 2)
    .map((p) => p[0]?.toUpperCase() ?? '')
    .join('');
}

export function Header({
  title,
  subtitle,
  user,
  academicTermLabel,
  onOpenMobileMenu,
  onSignOut,
}: HeaderProps) {
  return (
    <header className="topbar">
      <div className="topbar__left">
        <button
          type="button"
          className="topbar__menu-btn"
          onClick={onOpenMobileMenu}
          aria-label="Open navigation menu"
        >
          <Menu size={19} />
        </button>

        <div className="topbar__title-group">
          <h1 className="topbar__title">{title}</h1>
          <p className="topbar__subtitle">{subtitle}</p>
        </div>
      </div>

      <div className="topbar__right">
        <div className="topbar__term-pill" title="Active Academic Term">
          <span className="topbar__term-dot" aria-hidden="true" />
          <span>{academicTermLabel}</span>
        </div>

        {USE_MOCK_API && (
          <span className="topbar__mode-pill" title="Using blueprint mock adapter">
            Preview Data
          </span>
        )}

        <div className="topbar__user">
          <div className="topbar__avatar" aria-hidden="true">
            {getInitials(user.fullName)}
          </div>
          <div className="topbar__user-meta">
            <span className="topbar__user-name">{user.fullName}</span>
            <span className="topbar__user-role">
              {user.role} {user.departmentCode ? `• ${user.departmentCode}` : ''}
            </span>
          </div>
          <button
            type="button"
            className="topbar__logout-btn"
            onClick={onSignOut}
            aria-label="Sign out"
            title="Sign out"
          >
            <LogOut size={16} />
          </button>
        </div>
      </div>
    </header>
  );
}
