import { Menu } from 'lucide-react';
import { StatusIndicator, type ServiceState } from '../ui/StatusIndicator';

interface TopbarProps {
  title: string;
  backendState: ServiceState;
  backendLabel: string;
  onOpenMobile: () => void;
}

export function Topbar({ title, backendState, backendLabel, onOpenMobile }: TopbarProps) {
  return (
    <header className="sticky top-0 z-30 flex h-16 items-center justify-between border-b border-slate-200 bg-white/95 px-4 backdrop-blur sm:px-6">
      <div className="flex items-center gap-3">
        <button
          type="button"
          onClick={onOpenMobile}
          className="rounded-lg p-2 text-slate-600 hover:bg-slate-100 hover:text-slate-900 lg:hidden"
          aria-label="Open navigation menu"
        >
          <Menu className="h-5 w-5" />
        </button>
        <div>
          <h1 className="text-base font-semibold text-slate-900 sm:text-lg">{title}</h1>
        </div>
      </div>

      <div className="flex items-center gap-3">
        <StatusIndicator label={backendLabel} state={backendState} />
        <div className="hidden items-center gap-2 rounded-lg border border-slate-200 bg-slate-50 px-3 py-1.5 text-xs font-medium text-slate-600 sm:flex">
          <span className="h-2 w-2 rounded-full bg-slate-400" aria-hidden="true" />
          <span>Auth Deferred (Phase 2)</span>
        </div>
      </div>
    </header>
  );
}
