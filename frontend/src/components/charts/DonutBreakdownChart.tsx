export interface DonutSlice {
  label: string;
  value: number;
  color: string;
}

interface DonutBreakdownChartProps {
  title: string;
  slices: DonutSlice[];
  valueFormatter?: (value: number) => string;
  emptyMessage?: string;
}

const DEFAULT_COLORS = ['#4f46e5', '#10b981', '#f59e0b', '#ef4444', '#6366f1', '#64748b'];

export function DonutBreakdownChart({
  title,
  slices,
  valueFormatter = (v) => v.toFixed(2),
  emptyMessage = 'No breakdown data available.',
}: DonutBreakdownChartProps) {
  const positiveSlices = slices.filter((s) => Number.isFinite(s.value) && s.value > 0);
  const total = positiveSlices.reduce((acc, s) => acc + s.value, 0);

  if (positiveSlices.length === 0 || total <= 0) {
    return (
      <div className="flex h-48 items-center justify-center rounded-lg border border-dashed border-slate-200 bg-slate-50/60 px-4 text-center text-xs text-slate-500">
        {emptyMessage}
      </div>
    );
  }

  const radius = 52;
  const circumference = 2 * Math.PI * radius;
  let cumulative = 0;

  return (
    <div className="flex flex-col items-center gap-4 sm:flex-row">
      <svg
        width={140}
        height={140}
        viewBox="0 0 140 140"
        role="img"
        aria-label={title}
        className="shrink-0"
      >
        <g transform="rotate(-90 70 70)">
          {positiveSlices.map((slice, idx) => {
            const fraction = slice.value / total;
            const dash = fraction * circumference;
            const offset = -cumulative * circumference;
            cumulative += fraction;
            const color = slice.color || DEFAULT_COLORS[idx % DEFAULT_COLORS.length];
            return (
              <circle
                key={slice.label}
                cx={70}
                cy={70}
                r={radius}
                fill="transparent"
                stroke={color}
                strokeWidth={20}
                strokeDasharray={`${dash} ${circumference}`}
                strokeDashoffset={offset}
              >
                <title>{`${slice.label}: ${valueFormatter(slice.value)} (${(fraction * 100).toFixed(1)}%)`}</title>
              </circle>
            );
          })}
        </g>
        <text x={70} y={67} textAnchor="middle" className="fill-slate-400 text-[10px] font-medium">
          Total
        </text>
        <text x={70} y={81} textAnchor="middle" className="fill-slate-900 text-xs font-bold">
          {valueFormatter(total)}
        </text>
      </svg>

      <ul className="w-full space-y-2 text-xs">
        {positiveSlices.map((slice, idx) => {
          const pct = ((slice.value / total) * 100).toFixed(1);
          const color = slice.color || DEFAULT_COLORS[idx % DEFAULT_COLORS.length];
          return (
            <li key={slice.label} className="flex items-center justify-between gap-2">
              <span className="flex items-center gap-2 text-slate-700">
                <span
                  className="h-2.5 w-2.5 shrink-0 rounded-full"
                  style={{ backgroundColor: color }}
                  aria-hidden="true"
                />
                <span>{slice.label}</span>
              </span>
              <span className="font-medium text-slate-900">
                {valueFormatter(slice.value)} <span className="text-slate-500">({pct}%)</span>
              </span>
            </li>
          );
        })}
      </ul>
    </div>
  );
}
