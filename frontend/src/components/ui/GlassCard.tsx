import type { ReactNode } from 'react';
import './ui.css';

interface GlassCardProps {
  title?: string;
  subtitle?: string;
  action?: ReactNode;
  interactive?: boolean;
  className?: string;
  children: ReactNode;
}

export function GlassCard({
  title,
  subtitle,
  action,
  interactive = false,
  className = '',
  children,
}: GlassCardProps) {
  return (
    <section
      className={`glass-card ${interactive ? 'glass-card--interactive' : ''} ${className}`.trim()}
    >
      {(title || subtitle || action) && (
        <header className="glass-card__header">
          <div>
            {title && <h2 className="glass-card__title">{title}</h2>}
            {subtitle && <p className="glass-card__subtitle">{subtitle}</p>}
          </div>
          {action && <div>{action}</div>}
        </header>
      )}
      {children}
    </section>
  );
}
