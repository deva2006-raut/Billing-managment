import type { ReactNode } from 'react';
import { Navigate } from 'react-router-dom';
import { useAuth } from '../../context/AuthContext';

export function GuestRoute({ children }: { children: ReactNode }) {
  const { isInitializing, isAuthenticated, user } = useAuth();

  if (isInitializing) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-slate-50">
        <div className="rounded-xl border border-slate-200 bg-white px-6 py-4 text-sm font-medium text-slate-600 shadow-sm">
          Loading SmartBiz...
        </div>
      </div>
    );
  }

  if (isAuthenticated && user) {
    return <Navigate to={user.activeBusinessId ? '/' : '/onboarding'} replace />;
  }

  return <>{children}</>;
}
