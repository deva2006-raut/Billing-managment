import { Badge } from './Badge';

export type ServiceState = 'checking' | 'online' | 'degraded' | 'offline';

interface StatusIndicatorProps {
  label: string;
  state: ServiceState;
  hideLabelOnMobile?: boolean;
}

const STATE_MAP: Record<ServiceState, { tone: 'neutral' | 'success' | 'warning' | 'danger'; dot: string }> = {
  checking: { tone: 'neutral', dot: 'bg-slate-400 animate-pulse' },
  online: { tone: 'success', dot: 'bg-emerald-500' },
  degraded: { tone: 'warning', dot: 'bg-amber-500' },
  offline: { tone: 'danger', dot: 'bg-rose-500' },
};

export function StatusIndicator({ label, state, hideLabelOnMobile = false }: StatusIndicatorProps) {
  const style = STATE_MAP[state];
  return (
    <span role="status" aria-label={label} title={label}>
      <Badge tone={style.tone}>
        <span className={`h-2 w-2 rounded-full ${style.dot}`} aria-hidden="true" />
        <span className={hideLabelOnMobile ? 'hidden sm:inline' : undefined}>{label}</span>
      </Badge>
    </span>
  );
}
