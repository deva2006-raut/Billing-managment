import { useState, type FormEvent } from 'react';
import { Button } from '../ui/Button';
import { getLocalTodayIso } from '../../lib/formatters';
import type { DateRangeParams, DateRangePreset } from '../../services/analyticsService';

interface DateRangeFilterBarProps {
  value: DateRangeParams;
  onChange: (next: DateRangeParams) => void;
}

const PRESETS: Array<{ value: DateRangePreset; label: string }> = [
  { value: 'TODAY', label: 'Today' },
  { value: 'THIS_WEEK', label: 'This Week' },
  { value: 'THIS_MONTH', label: 'This Month' },
  { value: 'THIS_YEAR', label: 'This Year' },
  { value: 'CUSTOM', label: 'Custom' },
];

export function DateRangeFilterBar({ value, onChange }: DateRangeFilterBarProps) {
  const activePreset: DateRangePreset = value.preset ?? 'THIS_MONTH';
  const [fromInput, setFromInput] = useState(value.from ?? '');
  const [toInput, setToInput] = useState(value.to ?? '');
  const [rangeError, setRangeError] = useState<string | null>(null);

  const handlePresetClick = (preset: DateRangePreset) => {
    setRangeError(null);
    if (preset !== 'CUSTOM') {
      onChange({ preset });
    } else {
      const today = getLocalTodayIso();
      const nextFrom = fromInput || today;
      const nextTo = toInput || today;
      setFromInput(nextFrom);
      setToInput(nextTo);
      onChange({ preset: 'CUSTOM', from: nextFrom, to: nextTo });
    }
  };

  const handleCustomSubmit = (event: FormEvent) => {
    event.preventDefault();
    if (!fromInput || !toInput) {
      setRangeError('Select both start and end dates.');
      return;
    }
    if (fromInput > toInput) {
      setRangeError('Start date cannot be after end date.');
      return;
    }
    setRangeError(null);
    onChange({ preset: 'CUSTOM', from: fromInput, to: toInput });
  };

  return (
    <div className="flex flex-col gap-2">
      <div className="flex flex-wrap items-center gap-1.5" role="group" aria-label="Date range presets">
        {PRESETS.map((p) => (
          <button
            key={p.value}
            type="button"
            onClick={() => handlePresetClick(p.value)}
            className={`rounded-lg px-3 py-1.5 text-xs font-medium transition-colors ${
              activePreset === p.value
                ? 'bg-brand-600 text-white shadow-sm'
                : 'border border-slate-300 bg-white text-slate-700 hover:bg-slate-50'
            }`}
          >
            {p.label}
          </button>
        ))}
      </div>

      {activePreset === 'CUSTOM' && (
        <form onSubmit={handleCustomSubmit} className="flex flex-wrap items-center gap-2">
          <input
            type="date"
            value={fromInput}
            onChange={(e) => setFromInput(e.target.value)}
            aria-label="Custom range start date"
            className="rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 text-xs text-slate-800"
          />
          <span className="text-xs text-slate-500">to</span>
          <input
            type="date"
            value={toInput}
            onChange={(e) => setToInput(e.target.value)}
            aria-label="Custom range end date"
            className="rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 text-xs text-slate-800"
          />
          <Button type="submit" variant="secondary">
            Apply Range
          </Button>
          {rangeError && (
            <span role="alert" className="text-xs text-rose-600">
              {rangeError}
            </span>
          )}
        </form>
      )}
    </div>
  );
}
