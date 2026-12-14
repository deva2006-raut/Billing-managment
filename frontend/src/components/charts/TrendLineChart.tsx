import { useState } from 'react';

export interface TrendSeries {
  id: string;
  label: string;
  color: string;
  values: Array<number | null>;
}

export interface ConfidenceBand {
  lower: number[];
  upper: number[];
  color?: string;
}

interface TrendLineChartProps {
  title: string;
  labels: string[];
  series: TrendSeries[];
  confidenceBand?: ConfidenceBand;
  valueFormatter?: (value: number) => string;
  emptyMessage?: string;
}

export function TrendLineChart({
  title,
  labels,
  series,
  confidenceBand,
  valueFormatter = (v) => v.toFixed(2),
  emptyMessage = 'No trend data recorded for the selected period.',
}: TrendLineChartProps) {
  const [hoveredIdx, setHoveredIdx] = useState<number | null>(null);

  const numericValues: number[] = [];
  for (const s of series) {
    for (const v of s.values) {
      if (v !== null && Number.isFinite(v)) {
        numericValues.push(v);
      }
    }
  }
  if (confidenceBand) {
    for (const v of confidenceBand.lower) {
      if (Number.isFinite(v)) numericValues.push(v);
    }
    for (const v of confidenceBand.upper) {
      if (Number.isFinite(v)) numericValues.push(v);
    }
  }

  if (labels.length === 0 || numericValues.length === 0) {
    return (
      <div className="flex h-56 items-center justify-center rounded-lg border border-dashed border-slate-200 bg-slate-50/60 px-4 text-center text-xs text-slate-500">
        {emptyMessage}
      </div>
    );
  }

  const width = 640;
  const height = 220;
  const padLeft = 56;
  const padRight = 18;
  const padTop = 18;
  const padBottom = 32;
  const innerW = width - padLeft - padRight;
  const innerH = height - padTop - padBottom;

  const rawMin = Math.min(0, ...numericValues);
  const rawMax = Math.max(1, ...numericValues);
  const span = rawMax - rawMin || 1;

  const getX = (idx: number) =>
    labels.length === 1
      ? padLeft + innerW / 2
      : padLeft + (idx / (labels.length - 1)) * innerW;

  const getY = (val: number) => padTop + innerH - ((val - rawMin) / span) * innerH;

  const zeroY = getY(0);

  let bandPath = '';
  if (
    confidenceBand &&
    confidenceBand.lower.length === labels.length &&
    confidenceBand.upper.length === labels.length
  ) {
    const topPts = confidenceBand.upper
      .map((u, idx) => `${getX(idx).toFixed(1)},${getY(u).toFixed(1)}`)
      .join(' L ');
    const botPts = [...confidenceBand.lower]
      .reverse()
      .map((l, revIdx) => {
        const idx = labels.length - 1 - revIdx;
        return `${getX(idx).toFixed(1)},${getY(l).toFixed(1)}`;
      })
      .join(' L ');
    bandPath = `M ${topPts} L ${botPts} Z`;
  }

  const xTickStep = Math.max(1, Math.ceil(labels.length / 6));

  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex flex-wrap items-center gap-3 text-xs">
          {series.map((s) => (
            <span key={s.id} className="inline-flex items-center gap-1.5 text-slate-700">
              <span
                className="h-2.5 w-2.5 rounded-full"
                style={{ backgroundColor: s.color }}
                aria-hidden="true"
              />
              {s.label}
            </span>
          ))}
          {confidenceBand && (
            <span className="inline-flex items-center gap-1.5 text-slate-500">
              <span className="h-2.5 w-3 rounded-sm bg-brand-200" aria-hidden="true" />
              Confidence Band
            </span>
          )}
        </div>
        {hoveredIdx !== null && labels[hoveredIdx] && (
          <div className="rounded bg-slate-900 px-2 py-0.5 text-[11px] text-white">
            <span className="font-semibold">{labels[hoveredIdx]}</span>
            {series.map((s) => {
              const val = s.values[hoveredIdx];
              return (
                <span key={s.id} className="ml-2">
                  {s.label}: {val !== null && val !== undefined ? valueFormatter(val) : 'N/A'}
                </span>
              );
            })}
          </div>
        )}
      </div>

      <svg
        viewBox={`0 0 ${width} ${height}`}
        className="h-56 w-full overflow-visible"
        role="img"
        aria-label={title}
      >
        {[0, 0.25, 0.5, 0.75, 1].map((t) => {
          const val = rawMin + t * span;
          const y = getY(val);
          return (
            <g key={t}>
              <line
                x1={padLeft}
                y1={y}
                x2={width - padRight}
                y2={y}
                stroke={Math.abs(val) < 0.01 ? '#94a3b8' : '#e2e8f0'}
                strokeDasharray={Math.abs(val) < 0.01 ? undefined : '3 3'}
                strokeWidth={1}
              />
              <text
                x={padLeft - 6}
                y={y + 3}
                textAnchor="end"
                className="fill-slate-500 text-[10px]"
              >
                {valueFormatter(val)}
              </text>
            </g>
          );
        })}

        {rawMin < 0 && (
          <line
            x1={padLeft}
            y1={zeroY}
            x2={width - padRight}
            y2={zeroY}
            stroke="#64748b"
            strokeWidth={1}
          />
        )}

        {bandPath && (
          <path
            d={bandPath}
            fill={confidenceBand?.color ?? '#6366f1'}
            fillOpacity={0.14}
          />
        )}

        {series.map((s) => {
          const segments: string[] = [];
          let currentSeg: string[] = [];
          s.values.forEach((val, idx) => {
            if (val === null || !Number.isFinite(val)) {
              if (currentSeg.length > 0) {
                segments.push(`M ${currentSeg.join(' L ')}`);
                currentSeg = [];
              }
            } else {
              currentSeg.push(`${getX(idx).toFixed(1)},${getY(val).toFixed(1)}`);
            }
          });
          if (currentSeg.length > 0) {
            segments.push(`M ${currentSeg.join(' L ')}`);
          }

          return (
            <g key={s.id}>
              {segments.map((d, segIdx) => (
                <path
                  key={segIdx}
                  d={d}
                  fill="none"
                  stroke={s.color}
                  strokeWidth={2.25}
                  strokeLinecap="round"
                  strokeLinejoin="round"
                />
              ))}
              {s.values.map((val, idx) => {
                if (val === null || !Number.isFinite(val)) return null;
                return (
                  <circle
                    key={idx}
                    cx={getX(idx)}
                    cy={getY(val)}
                    r={hoveredIdx === idx ? 4.5 : 3}
                    fill={s.color}
                    stroke="#ffffff"
                    strokeWidth={1.5}
                    onMouseEnter={() => setHoveredIdx(idx)}
                    onMouseLeave={() => setHoveredIdx(null)}
                  >
                    <title>{`${labels[idx]} — ${s.label}: ${valueFormatter(val)}`}</title>
                  </circle>
                );
              })}
            </g>
          );
        })}

        {labels.map((lbl, idx) => {
          if (idx % xTickStep !== 0 && idx !== labels.length - 1) return null;
          return (
            <text
              key={lbl + idx}
              x={getX(idx)}
              y={height - 8}
              textAnchor="middle"
              className="fill-slate-500 text-[10px]"
            >
              {lbl.length > 10 ? lbl.slice(5) : lbl}
            </text>
          );
        })}
      </svg>
    </div>
  );
}
