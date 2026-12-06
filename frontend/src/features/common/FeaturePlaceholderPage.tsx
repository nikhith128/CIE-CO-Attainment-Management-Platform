import { ArrowLeft, Layers } from 'lucide-react';
import { Link } from 'react-router-dom';
import { GlassCard } from '../../components/ui/GlassCard';

interface FeaturePlaceholderPageProps {
  title: string;
  description: string;
  endpointHint: string;
}

export function FeaturePlaceholderPage({
  title,
  description,
  endpointHint,
}: FeaturePlaceholderPageProps) {
  return (
    <GlassCard
      title={title}
      subtitle="Module scaffolded in Midnight Aurora design system"
      action={
        <Link to="/dashboard" className="aurora-btn aurora-btn--ghost">
          <ArrowLeft size={15} />
          <span>Back to Dashboard</span>
        </Link>
      }
    >
      <div
        style={{
          display: 'flex',
          flexDirection: 'column',
          gap: 14,
          padding: '18px 4px',
        }}
      >
        <div
          style={{
            width: 44,
            height: 44,
            borderRadius: 12,
            display: 'grid',
            placeItems: 'center',
            background: 'var(--accent-violet-soft)',
            border: '1px solid var(--accent-violet-border)',
            color: 'var(--accent-violet-bright)',
          }}
        >
          <Layers size={20} />
        </div>

        <p style={{ color: 'var(--text-secondary)', maxWidth: 680, lineHeight: 1.6 }}>
          {description}
        </p>

        <div
          style={{
            padding: '10px 14px',
            borderRadius: 10,
            background: 'rgba(6, 10, 23, 0.55)',
            border: '1px solid var(--border-subtle)',
            fontFamily: 'var(--font-mono)',
            fontSize: '0.78rem',
            color: 'var(--accent-turquoise)',
          }}
        >
          Blueprint API Contract: {endpointHint}
        </div>
      </div>
    </GlassCard>
  );
}
