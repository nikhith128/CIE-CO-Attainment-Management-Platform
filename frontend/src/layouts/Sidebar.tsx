import { ChevronLeft, ChevronRight, GraduationCap, X } from 'lucide-react';
import { NavLink } from 'react-router-dom';
import type { UserRole } from '../api/types';
import { NAV_ITEMS, type NavItemConfig } from './navigationConfig';

interface SidebarProps {
  userRole: UserRole;
  collapsed: boolean;
  mobileOpen: boolean;
  onToggleCollapse: () => void;
  onCloseMobile: () => void;
}

const SECTIONS: NavItemConfig['section'][] = [
  'Overview',
  'Assessment Flow',
  'Attainment & Governance',
];

export function Sidebar({
  userRole,
  collapsed,
  mobileOpen,
  onToggleCollapse,
  onCloseMobile,
}: SidebarProps) {
  const visibleItems = NAV_ITEMS.filter((item) => item.roles.includes(userRole));

  const sidebarClasses = [
    'sidebar',
    collapsed ? 'sidebar--collapsed' : '',
    mobileOpen ? 'sidebar--mobile-open' : '',
  ]
    .filter(Boolean)
    .join(' ');

  return (
    <>
      {mobileOpen && (
        <div
          className="sidebar-backdrop"
          onClick={onCloseMobile}
          aria-hidden="true"
        />
      )}

      <aside className={sidebarClasses} aria-label="Primary navigation">
        <div className="sidebar__top">
          <div className="sidebar__brand">
            <div className="sidebar__logo" aria-hidden="true">
              <GraduationCap size={20} strokeWidth={2.2} />
            </div>
            <div className="sidebar__brand-text">
              <span className="sidebar__brand-name">CIE–CO Aurora</span>
              <span className="sidebar__brand-tag">OBE Platform</span>
            </div>
          </div>

          <button
            type="button"
            className="sidebar__collapse-btn"
            onClick={onToggleCollapse}
            aria-label={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
            title={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
          >
            {collapsed ? <ChevronRight size={16} /> : <ChevronLeft size={16} />}
          </button>

          {mobileOpen && (
            <button
              type="button"
              className="topbar__menu-btn"
              style={{ display: 'grid' }}
              onClick={onCloseMobile}
              aria-label="Close navigation drawer"
            >
              <X size={18} />
            </button>
          )}
        </div>

        <nav className="sidebar__nav">
          {SECTIONS.map((section) => {
            const sectionItems = visibleItems.filter((item) => item.section === section);
            if (sectionItems.length === 0) return null;

            return (
              <div key={section}>
                <div className="sidebar__group-label">{section}</div>
                <div className="sidebar__list">
                  {sectionItems.map((item) => {
                    const Icon = item.icon;
                    return (
                      <NavLink
                        key={item.id}
                        to={item.path}
                        onClick={onCloseMobile}
                        title={collapsed ? item.label : undefined}
                        className={({ isActive }) =>
                          `sidebar__link ${isActive ? 'sidebar__link--active' : ''}`
                        }
                      >
                        <Icon size={18} className="sidebar__link-icon" />
                        <span className="sidebar__link-text">{item.label}</span>
                        {item.badge && <span className="sidebar__badge">{item.badge}</span>}
                      </NavLink>
                    );
                  })}
                </div>
              </div>
            );
          })}
        </nav>

        {!collapsed && (
          <div className="sidebar__footer">
            <div className="sidebar__policy-chip">
              <span className="sidebar__policy-title">Calculation Engine Ready</span>
              <span className="sidebar__policy-meta">Policy v2.4.1 • 50/50 • 90/10</span>
            </div>
          </div>
        )}
      </aside>
    </>
  );
}
