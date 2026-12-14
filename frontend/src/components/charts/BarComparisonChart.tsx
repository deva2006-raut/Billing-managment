import { useState } from 'react';

export interface BarSeries {
  id: string;
  label: string;
  color: string;
  values: Array<number | null>;
}

interface BarComparisonChartProps {
  title: string;
  labels: string[];
  series: BarSeries[];
  valueFormatter?: (value: number) => string;
  emptyMessage?: string;
}

export function BarComparisonChart({
  title,
  labels,
  series,
  valueFormatter = (v) => v.toFixed(2),
  emptyMessage = 'No comparison data available for the selected range.',
}: BarComparisonChartProps) {
  const [hoveredGroup, setHoveredGroup] = useState<number | null>(null);

  const numericValues: number[] = [];
  for (const s of series) {
    for (const v of s.values) {
      if (v !== null && Number.isFinite(v)) {
        numericValues.push(v);
      }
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
  const padRight = 16;
  const padTop = 16;
  const padBottom = 34;
  const innerW = width - padLeft - padRight;
  const innerH = height - padTop - padBottom;

  const rawMin = Math.min(0, ...numericValues);
  const rawMax = Math.max(1, ...numericValues);
  const span = rawMax - rawMin || 1;
  const getY = (val: number) => padTop + innerH - ((val - rawMin) / span) * innerH;
  const zeroY = getY(0);

  const groupWidth = innerW / labels.length;
  const barSlot = Math.min(28, (groupWidth * 0.72) / Math.max(1, series.length));
  const totalBarsWidth = barSlot * series.length;

  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex flex-wrap items-center gap-3 text-xs">
          {series.map((s) => (
            <span key={s.id} className="inline-flex items-center gap-1.5 text-slate-700">
              <span
                className="h-2.5 w-2.5 rounded-sm"
                style={{ backgroundColor: s.color }}
                aria-hidden="true"
              />
              {s.label}
            </span>
          ))}
        </div>
        {hoveredGroup !== null && labels[hoveredGroup] && (
          <div className="rounded bg-slate-900 px-2 py-0.5 text-[11px] text-white">
            <span className="font-semibold">{labels[hoveredGroup]}</span>
            {series.map((s) => {
              const val = s.values[hoveredGroup];
              return (
                <span key={s.id} className="ml-2">
                  {s.label}: {val !== null && val !== undefined ? valueFormatter(val) : 'Unavailable'}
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

        {labels.map((lbl, gIdx) => {
          const groupLeft = padLeft + gIdx * groupWidth + (groupWidth - totalBarsWidth) / 2;
          return (
            <g
              key={lbl + gIdx}
              onMouseEnter={() => setHoveredGroup(gIdx)}
              onMouseLeave={() => setHoveredGroup(null)}
            >
              {series.map((s, sIdx) => {
                const val = s.values[gIdx];
                if (val === null || !Number.isFinite(val)) return null;
                const valY = getY(val);
                const yTop = Math.min(zeroY, valY);
                const rectH = Math.max(2, Math.abs(zeroY - valY));
                const x = groupLeft + sIdx * barSlot;
                return (
                  <rect
                    key={s.id}
                    x={x}
                    y={yTop}
                    width={Math.max(4, barSlot - 2)}
                    height={rectH}
                    rx={2}
                    fill={s.color}
                    fillOpacity={hoveredGroup === gIdx ? 1 : 0.88}
                  >
                    <title>{`${lbl} — ${s.label}: ${valueFormatter(val)}`}</title>
                  </rect>
                );
              })}
              <text
                x={padLeft + gIdx * groupWidth + groupWidth / 2}
                y={height - 10}
                textAnchor="middle"
                className="fill-slate-500 text-[10px]"
              >
                {lbl.length > 10 ? lbl.slice(0, 10) : lbl}
              </text>
            </g>
          );
        })}
      </svg>
    </div>
  );
}
