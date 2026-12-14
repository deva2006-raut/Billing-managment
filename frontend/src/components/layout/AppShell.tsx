import { useCallback, useEffect, useState, type ReactNode } from 'react';
import { useLocation } from 'react-router-dom';
import { useAuth } from '../../context/AuthContext';
import { fetchBackendHealth, type BackendHealth } from '../../services/healthService';
import type { ServiceState } from '../ui/StatusIndicator';
import { NAV_ITEMS, Sidebar } from './Sidebar';
import { Topbar } from './Topbar';

export interface AppHealthContext {
  health: BackendHealth | null;
  state: ServiceState;
  error: string | null;
  refresh: () => Promise<void>;
}

interface AppShellProps {
  children: (healthCtx: AppHealthContext) => ReactNode;
}

export function AppShell({ children }: AppShellProps) {
  const { user } = useAuth();
  const [mobileOpen, setMobileOpen] = useState(false);
  const [health, setHealth] = useState<BackendHealth | null>(null);
  const [healthState, setHealthState] = useState<ServiceState>('checking');
  const [healthError, setHealthError] = useState<string | null>(null);
  const location = useLocation();

  const refreshHealth = useCallback(async () => {
    setHealthState('checking');
    setHealthError(null);
    try {
      const data = await fetchBackendHealth();
      setHealth(data);
      setHealthState(data.status === 'UP' ? 'online' : 'degraded');
    } catch (err) {
      setHealth(null);
      setHealthState('offline');
      setHealthError(err instanceof Error ? err.message : 'Backend API unreachable');
    }
  }, []);

  useEffect(() => {
    void refreshHealth();
  }, [refreshHealth]);

  const currentNav = NAV_ITEMS.find((item) =>
    item.to === '/' ? location.pathname === '/' : location.pathname.startsWith(item.to),
  );
  const pageTitle = currentNav?.label ?? 'SmartBiz';

  const backendLabel =
    healthState === 'checking'
      ? 'API Checking'
      : healthState === 'online'
        ? 'API Online'
        : healthState === 'degraded'
          ? 'API Degraded'
          : 'API Offline';

  return (
    <div className="flex min-h-screen bg-slate-50 text-slate-900">
      <Sidebar mobileOpen={mobileOpen} onCloseMobile={() => setMobileOpen(false)} />

      <div className="flex min-w-0 flex-1 flex-col">
        <Topbar
          title={pageTitle}
          backendState={healthState}
          backendLabel={backendLabel}
          onOpenMobile={() => setMobileOpen(true)}
        />

        <main className="flex-1 p-4 sm:p-6 lg:p-8">
          <div key={user?.activeBusinessId ?? 'no-biz'} className="mx-auto max-w-7xl">
            {children({
              health,
              state: healthState,
              error: healthError,
              refresh: refreshHealth,
            })}
          </div>
        </main>
      </div>
    </div>
  );
}
