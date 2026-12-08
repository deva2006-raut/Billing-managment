import { LogOut, Menu } from 'lucide-react';
import { useAuth } from '../../context/AuthContext';
import { Badge } from '../ui/Badge';
import { Button } from '../ui/Button';
import { StatusIndicator, type ServiceState } from '../ui/StatusIndicator';

interface TopbarProps {
  title: string;
  backendState: ServiceState;
  backendLabel: string;
  onOpenMobile: () => void;
}

export function Topbar({ title, backendState, backendLabel, onOpenMobile }: TopbarProps) {
  const { user, switchBusiness, logout } = useAuth();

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

      <div className="flex items-center gap-2 sm:gap-3">
        <StatusIndicator label={backendLabel} state={backendState} />

        {user && user.memberships.length > 0 && (
          <select
            aria-label="Active business workspace"
            value={user.activeBusinessId ?? ''}
            onChange={(e) => {
              if (e.target.value) {
                void switchBusiness(e.target.value);
              }
            }}
            className="hidden rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 text-xs font-medium text-slate-700 focus:border-brand-500 focus:outline-none md:block"
          >
            {user.memberships.map((m) => (
              <option key={m.businessId} value={m.businessId}>
                {m.businessName} ({m.role})
              </option>
            ))}
          </select>
        )}

        {user?.activeRole && (
          <Badge tone="brand" className="hidden sm:inline-flex">
            {user.activeRole}
          </Badge>
        )}

        <Button
          variant="secondary"
          onClick={() => void logout()}
          aria-label="Logout"
          className="px-2.5 py-1.5 text-xs"
        >
          <LogOut className="h-3.5 w-3.5" aria-hidden="true" />
          <span className="hidden sm:inline">Logout</span>
        </Button>
      </div>
    </header>
  );
}
