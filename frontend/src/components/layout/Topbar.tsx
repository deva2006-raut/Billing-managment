import { LogOut, Menu } from 'lucide-react';
import { useState } from 'react';
import { useAuth } from '../../context/AuthContext';
import { extractErrorMessage } from '../../lib/formatters';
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
  const [isSwitching, setIsSwitching] = useState(false);
  const [switchError, setSwitchError] = useState<string | null>(null);

  const handleBusinessChange = async (businessId: string) => {
    if (!businessId || businessId === user?.activeBusinessId || isSwitching) {
      return;
    }
    setIsSwitching(true);
    setSwitchError(null);
    try {
      await switchBusiness(businessId);
    } catch (err) {
      setSwitchError(extractErrorMessage(err, 'Unable to switch active business workspace.'));
    } finally {
      setIsSwitching(false);
    }
  };

  return (
    <header className="sticky top-0 z-30 flex h-16 min-w-0 items-center justify-between gap-2 border-b border-slate-200 bg-white/95 px-3 backdrop-blur sm:gap-3 sm:px-6">
      <div className="flex min-w-0 flex-1 items-center gap-2 sm:gap-3">
        <button
          type="button"
          onClick={onOpenMobile}
          className="shrink-0 rounded-lg p-2 text-slate-600 hover:bg-slate-100 hover:text-slate-900 lg:hidden"
          aria-label="Open navigation menu"
        >
          <Menu className="h-5 w-5" />
        </button>
        <div className="min-w-0">
          <h1 className="truncate whitespace-nowrap text-base font-semibold text-slate-900 sm:text-lg">{title}</h1>
        </div>
      </div>

      <div className="flex shrink-0 items-center gap-1.5 sm:gap-3">
        {switchError && (
          <span role="alert" className="hidden text-xs font-medium text-rose-600 sm:inline">
            {switchError}
          </span>
        )}
        <StatusIndicator label={backendLabel} state={backendState} hideLabelOnMobile />

        {user && user.memberships.length > 0 && (
          <select
            aria-label="Active business workspace"
            value={user.activeBusinessId ?? ''}
            disabled={isSwitching}
            onChange={(e) => void handleBusinessChange(e.target.value)}
            className="w-[120px] min-w-0 rounded-lg border border-slate-300 bg-white px-2 py-1.5 text-xs font-medium text-slate-700 focus:border-brand-500 focus:outline-none disabled:opacity-60 sm:w-auto sm:max-w-xs sm:px-2.5"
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
          className="shrink-0 whitespace-nowrap px-2.5 py-1.5 text-xs"
        >
          <LogOut className="h-3.5 w-3.5" aria-hidden="true" />
          <span className="hidden sm:inline">Logout</span>
        </Button>
      </div>
    </header>
  );
}
