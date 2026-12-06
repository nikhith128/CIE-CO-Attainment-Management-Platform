import type { LucideIcon } from 'lucide-react';
import './ui.css';

export type StatAccent = 'violet' | 'turquoise' | 'amber' | 'emerald';

interface StatCardProps {
  label: string;
  value: string | number;
  hint: string;
  icon: LucideIcon;
  accent?: StatAccent;
  delta?: string;
  deltaTone?: 'positive' | 'warning' | 'neutral';
}

export function StatCard({
  label,
  value,
  hint,
  icon: Icon,
  accent = 'violet',
  delta,
  deltaTone = 'neutral',
}: StatCardProps) {
  return (
    <article className={`stat-card stat-card--${accent}`}>
      <div className="stat-card__glow" aria-hidden="true" />
      <div className="stat-card__top">
        <span className="stat-card__label">{label}</span>
        <div className="stat-card__icon" aria-hidden="true">
          <Icon size={18} />
        </div>
      </div>

      <div className="stat-card__value-row">
        <span className="stat-card__value tabular-nums">{value}</span>
        {delta && (
          <span className={`stat-card__delta stat-card__delta--${deltaTone}`}>{delta}</span>
        )}
      </div>

      <p className="stat-card__hint">{hint}</p>
    </article>
  );
}
