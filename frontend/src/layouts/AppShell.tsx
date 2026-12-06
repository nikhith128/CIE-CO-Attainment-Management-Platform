import { useEffect, useState } from 'react';
import { Outlet, useLocation } from 'react-router-dom';
import { useAuth } from '../features/auth/useAuth';
import { Header } from './Header';
import { ROUTE_TITLES } from './navigationConfig';
import { Sidebar } from './Sidebar';
import './AppShell.css';

export function AppShell() {
  const { user, signOut } = useAuth();
  const location = useLocation();
  const [sidebarCollapsed, setSidebarCollapsed] = useState(false);
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);

  useEffect(() => {
    function handleKeyDown(event: KeyboardEvent) {
      if (event.key === 'Escape') {
        setMobileMenuOpen(false);
      }
    }
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, []);

  if (!user) return null;

  const meta = ROUTE_TITLES[location.pathname] ?? {
    title: 'CIE–CO Attainment Platform',
    subtitle: 'Outcome-Based Academic Assessment Suite',
  };

  return (
    <div className="app-shell">
      <Sidebar
        userRole={user.role}
        collapsed={sidebarCollapsed}
        mobileOpen={mobileMenuOpen}
        onToggleCollapse={() => setSidebarCollapsed((prev) => !prev)}
        onCloseMobile={() => setMobileMenuOpen(false)}
      />

      <div className={`workspace ${sidebarCollapsed ? 'workspace--collapsed' : ''}`}>
        <Header
          title={meta.title}
          subtitle={meta.subtitle}
          user={user}
          academicTermLabel="AY 2025–26 • Odd Sem"
          onOpenMobileMenu={() => setMobileMenuOpen(true)}
          onSignOut={() => void signOut()}
        />

        <main className="workspace__content">
          <Outlet />
        </main>
      </div>
    </div>
  );
}
