import { useState } from 'react';
import type { CoAttainmentMetric } from '../../api/types';
import './charts.css';

interface CoAttainmentChartProps {
  data: CoAttainmentMetric[];
  maxScale?: number;
}

export function CoAttainmentChart({ data, maxScale = 3 }: CoAttainmentChartProps) {
  const [selectedIndex, setSelectedIndex] = useState(0);

  if (data.length === 0) {
    return (
      <div className="data-table__empty">
        No CO attainment metrics available yet.
      </div>
    );
  }

  const activeMetric = data[selectedIndex] ?? data[0];
  const targetPctFromBottom = Math.min(100, Math.max(0, (activeMetric.targetLevel / maxScale) * 100));

  return (
    <div className="co-chart">
      <div className="co-chart__legend">
        <div className="co-chart__legend-items">
          <span className="co-chart__legend-item">
            <span className="co-chart__swatch co-chart__swatch--violet" />
            <span>Direct (50% Formative + 50% Summative)</span>
          </span>
          <span className="co-chart__legend-item">
            <span className="co-chart__swatch co-chart__swatch--turquoise" />
            <span>Final CO (90% Direct + 10% CES)</span>
          </span>
          <span className="co-chart__legend-item">
            <span className="co-chart__swatch co-chart__swatch--amber-line" />
            <span>Target Level ({activeMetric.targetLevel.toFixed(2)})</span>
          </span>
        </div>
        <span className="tabular-nums">Scale: 0.00 – {maxScale.toFixed(2)}</span>
      </div>

      <div className="co-chart__canvas" role="img" aria-label="CO1 to CO6 attainment bar chart">
        <div className="co-chart__y-axis" aria-hidden="true">
          <span>3.0</span>
          <span>2.0</span>
          <span>1.0</span>
          <span>0.0</span>
        </div>

        <div className="co-chart__grid-lines" aria-hidden="true">
          <div className="co-chart__grid-line" />
          <div className="co-chart__grid-line" />
          <div className="co-chart__grid-line" />
          <div className="co-chart__grid-line" />
        </div>

        <div
          className="co-chart__target-line"
          style={{
            bottom: `calc(32px + (100% - 48px) * ${targetPctFromBottom / 100})`,
          }}
        >
          <span className="co-chart__target-tag">
            Target {activeMetric.targetLevel.toFixed(2)}
          </span>
        </div>

        {data.map((item, idx) => {
          const directHeight = Math.min(100, (item.directAttainment / maxScale) * 100);
          const finalHeight = Math.min(100, (item.finalAttainment / maxScale) * 100);
          const isBelowTarget = item.finalAttainment < item.targetLevel;

          return (
            <div
              key={item.coCode}
              className="co-chart__group"
              tabIndex={0}
              onMouseEnter={() => setSelectedIndex(idx)}
              onFocus={() => setSelectedIndex(idx)}
              onClick={() => setSelectedIndex(idx)}
              aria-label={`${item.coCode}: Direct ${item.directAttainment.toFixed(2)}, Final ${item.finalAttainment.toFixed(2)}`}
            >
              <div className="co-chart__bars">
                <div
                  className="co-chart__bar co-chart__bar--direct"
                  style={{ height: `${directHeight}%` }}
                  title={`${item.coCode} Direct: ${item.directAttainment.toFixed(2)}`}
                />
                <div
                  className={`co-chart__bar ${isBelowTarget ? 'co-chart__bar--below' : 'co-chart__bar--final'}`}
                  style={{ height: `${finalHeight}%` }}
                  title={`${item.coCode} Final: ${item.finalAttainment.toFixed(2)}`}
                />
              </div>
              <span className="co-chart__x-label">{item.coCode}</span>
            </div>
          );
        })}
      </div>

      <div className="co-chart__inspector">
        <div className="co-chart__inspector-title">
          {activeMetric.coCode} — {activeMetric.label}
        </div>
        <div className="co-chart__inspector-metrics">
          <span>
            Formative: <strong>L{activeMetric.formativeLevel}</strong>
          </span>
          <span>
            Summative: <strong>L{activeMetric.summativeLevel}</strong>
          </span>
          <span>
            Indirect (CES): <strong>{activeMetric.indirectAttainment.toFixed(2)}</strong>
          </span>
          <span>
            Final: <strong>{activeMetric.finalAttainment.toFixed(2)}</strong>
          </span>
          <span>
            Target Met: <strong>{activeMetric.studentsMeetingTargetPct}%</strong>
          </span>
        </div>
      </div>
    </div>
  );
}
