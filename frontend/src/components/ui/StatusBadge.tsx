import './ui.css';

export type BadgeTone =
  | 'turquoise'
  | 'violet'
  | 'amber'
  | 'success'
  | 'danger'
  | 'neutral';

interface StatusBadgeProps {
  label: string;
  tone?: BadgeTone;
}

export function StatusBadge({ label, tone = 'neutral' }: StatusBadgeProps) {
  return (
    <span className={`status-badge status-badge--${tone}`}>
      <span className="status-badge__dot" aria-hidden="true" />
      <span>{label}</span>
    </span>
  );
}
