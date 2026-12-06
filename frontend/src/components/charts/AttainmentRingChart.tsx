import './charts.css';

export interface RingSegment {
  label: string;
  valuePct: number;
  color: string;
}

interface AttainmentRingChartProps {
  centerPct: number;
  centerCaption: string;
  segments: RingSegment[];
}

export function AttainmentRingChart({
  centerPct,
  centerCaption,
  segments,
}: AttainmentRingChartProps) {
  const radius = 56;
  const circumference = 2 * Math.PI * radius;
  const clampedPct = Math.min(100, Math.max(0, centerPct));
  const strokeDashoffset = circumference - (clampedPct / 100) * circumference;

  return (
    <div className="ring-widget">
      <div className="ring-widget__svg-wrap">
        <svg viewBox="0 0 140 140" width="148" height="148" aria-hidden="true">
          <defs>
            <linearGradient id="auroraRingGrad" x1="0%" y1="0%" x2="100%" y2="100%">
              <stop offset="0%" stopColor="#8b5cf6" />
              <stop offset="60%" stopColor="#2dd4bf" />
              <stop offset="100%" stopColor="#f59e0b" />
            </linearGradient>
          </defs>
          <circle
            cx="70"
            cy="70"
            r={radius}
            fill="none"
            stroke="rgba(148, 163, 184, 0.14)"
            strokeWidth="12"
          />
          <circle
            cx="70"
            cy="70"
            r={radius}
            fill="none"
            stroke="url(#auroraRingGrad)"
            strokeWidth="12"
            strokeLinecap="round"
            strokeDasharray={circumference}
            strokeDashoffset={strokeDashoffset}
            transform="rotate(-90 70 70)"
            style={{ transition: 'stroke-dashoffset 650ms cubic-bezier(0.22, 1, 0.36, 1)' }}
          />
        </svg>

        <div className="ring-widget__center">
          <span className="ring-widget__pct tabular-nums">{Math.round(clampedPct)}%</span>
          <span className="ring-widget__caption">{centerCaption}</span>
        </div>
      </div>

      <div className="ring-widget__breakdown">
        {segments.map((seg) => (
          <div key={seg.label} className="ring-widget__row">
            <div className="ring-widget__row-top">
              <span>{seg.label}</span>
              <span className="tabular-nums" style={{ fontWeight: 600 }}>
                {Math.round(seg.valuePct)}%
              </span>
            </div>
            <div className="ring-widget__track">
              <div
                className="ring-widget__fill"
                style={{
                  width: `${Math.min(100, Math.max(0, seg.valuePct))}%`,
                  background: seg.color,
                }}
              />
            </div>
          </div>
        ))}
      </div>
    </div>
  );
}
