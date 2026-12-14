import {
  BarChart3,
  Boxes,
  CreditCard,
  FileText,
  FolderTree,
  LayoutDashboard,
  Package,
  PlusCircle,
  Receipt,
  Settings,
  ShoppingCart,
  Sparkles,
  Users,
  X,
} from 'lucide-react';
import { Link, NavLink } from 'react-router-dom';
import { useAuth } from '../../context/AuthContext';

export interface NavItemConfig {
  label: string;
  to: string;
  phaseBadge?: string;
  icon: typeof LayoutDashboard;
}

export const NAV_ITEMS: NavItemConfig[] = [
  { label: 'Dashboard', to: '/', icon: LayoutDashboard },
  { label: 'Sales & POS', to: '/sales', icon: ShoppingCart },
  { label: 'Invoices', to: '/invoices', icon: FileText },
  { label: 'Payments', to: '/payments', icon: CreditCard },
  { label: 'Customers', to: '/customers', icon: Users },
  { label: 'Categories', to: '/categories', icon: FolderTree },
  { label: 'Products', to: '/products', icon: Package },
  { label: 'Inventory', to: '/inventory', icon: Boxes },
  { label: 'Expenses', to: '/expenses', icon: Receipt },
  { label: 'Reports', to: '/reports', icon: BarChart3 },
  { label: 'AI Insights', to: '/ai-insights', icon: Sparkles },
  { label: 'Settings', to: '/settings', icon: Settings },
];

interface SidebarProps {
  mobileOpen: boolean;
  onCloseMobile: () => void;
}

export function Sidebar({ mobileOpen, onCloseMobile }: SidebarProps) {
  const { user } = useAuth();
  const activeMembership = user?.memberships.find((m) => m.businessId === user.activeBusinessId);
  const isFinancialRole = user?.activeRole === 'OWNER' || user?.activeRole === 'ADMIN';
  const visibleNavItems = NAV_ITEMS.filter(
    (item) => item.to !== '/ai-insights' || isFinancialRole,
  );

  const navContent = (
    <div className="flex h-full flex-col bg-slate-900 text-slate-200">
      <div className="flex h-16 items-center justify-between border-b border-slate-800 px-5">
        <div className="flex items-center gap-2.5">
          <div className="flex h-8 w-8 items-center justify-center rounded-lg bg-brand-600 font-bold text-white">
            S
          </div>
          <div>
            <span className="text-base font-semibold tracking-tight text-white">SmartBiz</span>
            <span className="ml-2 rounded bg-slate-800 px-1.5 py-0.5 text-[10px] font-medium uppercase tracking-wider text-slate-300">
              P5
            </span>
          </div>
        </div>
        <button
          type="button"
          onClick={onCloseMobile}
          className="rounded-md p-1.5 text-slate-400 hover:bg-slate-800 hover:text-white lg:hidden"
          aria-label="Close navigation menu"
        >
          <X className="h-5 w-5" />
        </button>
      </div>

      <nav className="flex-1 space-y-1 overflow-y-auto px-3 py-4" aria-label="Main navigation">
        {visibleNavItems.map((item) => {
          const Icon = item.icon;
          return (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.to === '/'}
              onClick={onCloseMobile}
              className={({ isActive }) =>
                `flex items-center justify-between rounded-lg px-3 py-2.5 text-sm font-medium transition-colors ${
                  isActive
                    ? 'bg-brand-600 text-white shadow-sm'
                    : 'text-slate-300 hover:bg-slate-800 hover:text-white'
                }`
              }
            >
              <span className="flex items-center gap-3">
                <Icon className="h-4 w-4 shrink-0" aria-hidden="true" />
                <span>{item.label}</span>
              </span>
              {item.phaseBadge && (
                <span className="rounded bg-slate-800/80 px-1.5 py-0.5 text-[10px] font-semibold text-slate-300">
                  {item.phaseBadge}
                </span>
              )}
            </NavLink>
          );
        })}

        <div className="pt-3">
          <Link
            to="/onboarding"
            onClick={onCloseMobile}
            className="flex items-center gap-2 rounded-lg border border-slate-800 px-3 py-2 text-xs font-medium text-slate-300 hover:bg-slate-800 hover:text-white"
          >
            <PlusCircle className="h-3.5 w-3.5" aria-hidden="true" />
            <span>New Business</span>
          </Link>
        </div>
      </nav>

      <div className="border-t border-slate-800 p-4 text-xs text-slate-400">
        <p className="truncate font-medium text-slate-200">
          {activeMembership?.businessName ?? 'No Active Business'}
        </p>
        <p className="mt-0.5 truncate">{user?.email ?? ''}</p>
      </div>
    </div>
  );

  return (
    <>
      {mobileOpen && (
        <div
          className="fixed inset-0 z-40 bg-slate-900/60 backdrop-blur-sm lg:hidden"
          onClick={onCloseMobile}
          aria-hidden="true"
        />
      )}

      <aside
        className={`fixed inset-y-0 left-0 z-50 w-64 transform transition-transform duration-200 ease-out lg:static lg:translate-x-0 ${
          mobileOpen ? 'translate-x-0' : '-translate-x-full'
        }`}
      >
        {navContent}
      </aside>
    </>
  );
}
