import { Activity, Database, FileText, Package, RefreshCw, Server, ShoppingCart, Sparkles } from 'lucide-react';
import type { AppHealthContext } from '../components/layout/AppShell';
import { Badge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { Card, CardBody, CardHeader } from '../components/ui/Card';
import { PageHeader } from '../components/ui/PageHeader';
import { StatusIndicator } from '../components/ui/StatusIndicator';
import { useAuth } from '../context/AuthContext';

interface DashboardPageProps {
  healthCtx: AppHealthContext;
}

const KPI_PLACEHOLDERS = [
  { label: 'Total Products', icon: Package, phase: 'Phase 3' },
  { label: 'Sales Transactions', icon: ShoppingCart, phase: 'Phase 3' },
  { label: 'Invoices Issued', icon: FileText, phase: 'Phase 3' },
  { label: 'AI Forecast Signals', icon: Sparkles, phase: 'Phase 5' },
];

export function DashboardPage({ healthCtx }: DashboardPageProps) {
  const { health, state, error, refresh } = healthCtx;
  const { user } = useAuth();
  const activeMembership = user?.memberships.find((m) => m.businessId === user.activeBusinessId);

  return (
    <div>
      <PageHeader
        title="Platform Dashboard"
        subtitle={
          activeMembership
            ? `Active Workspace: ${activeMembership.businessName} (${activeMembership.role})`
            : 'Phase 2 Database & Authentication Active'
        }
        actions={
          <Button variant="secondary" onClick={() => void refresh()} disabled={state === 'checking'}>
            <RefreshCw className={`h-4 w-4 ${state === 'checking' ? 'animate-spin' : ''}`} />
            <span>Check Health</span>
          </Button>
        }
      />

      <div className="mb-6 grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
        {KPI_PLACEHOLDERS.map((kpi) => {
          const Icon = kpi.icon;
          return (
            <Card key={kpi.label}>
              <CardBody className="flex items-start justify-between">
                <div>
                  <p className="text-sm font-medium text-slate-500">{kpi.label}</p>
                  <p className="mt-2 text-2xl font-semibold text-slate-400">—</p>
                  <p className="mt-1 text-xs text-slate-400">Available in {kpi.phase}</p>
                </div>
                <div className="rounded-lg bg-slate-100 p-2.5 text-slate-500">
                  <Icon className="h-5 w-5" aria-hidden="true" />
                </div>
              </CardBody>
            </Card>
          );
        })}
      </div>

      <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
        <Card>
          <CardHeader className="flex items-center justify-between">
            <div className="flex items-center gap-2">
              <Server className="h-4 w-4 text-brand-600" aria-hidden="true" />
              <h3 className="text-sm font-semibold text-slate-900">Spring Boot Core API</h3>
            </div>
            <StatusIndicator
              label={
                state === 'online'
                  ? 'Connected'
                  : state === 'degraded'
                    ? 'Degraded'
                    : state === 'checking'
                      ? 'Checking'
                      : 'Offline'
              }
              state={state}
            />
          </CardHeader>
          <CardBody className="space-y-3 text-sm">
            {health ? (
              <dl className="grid grid-cols-2 gap-3">
                <div>
                  <dt className="text-xs text-slate-500">Service</dt>
                  <dd className="font-medium text-slate-900">{health.service}</dd>
                </div>
                <div>
                  <dt className="text-xs text-slate-500">Version</dt>
                  <dd className="font-medium text-slate-900">{health.version}</dd>
                </div>
                <div>
                  <dt className="text-xs text-slate-500">Database</dt>
                  <dd className="font-medium text-slate-900">{health.database}</dd>
                </div>
                <div>
                  <dt className="text-xs text-slate-500">Checked At</dt>
                  <dd className="font-medium text-slate-900">
                    {new Date(health.timestamp).toLocaleTimeString()}
                  </dd>
                </div>
              </dl>
            ) : (
              <p className="text-slate-600">
                {error ?? 'Connecting to /api/v1/health...'}
              </p>
            )}
          </CardBody>
        </Card>

        <Card>
          <CardHeader className="flex items-center justify-between">
            <div className="flex items-center gap-2">
              <Activity className="h-4 w-4 text-brand-600" aria-hidden="true" />
              <h3 className="text-sm font-semibold text-slate-900">Phase 2 Security & Database</h3>
            </div>
            <Badge tone="success">Active</Badge>
          </CardHeader>
          <CardBody>
            <ul className="space-y-3 text-sm text-slate-600">
              <li className="flex items-center justify-between">
                <span className="flex items-center gap-2">
                  <Database className="h-4 w-4 text-slate-400" aria-hidden="true" />
                  Flyway V2 core domain & auth schema validated
                </span>
                <Badge tone="success">Verified</Badge>
              </li>
              <li className="flex items-center justify-between">
                <span>JWT access token + HttpOnly refresh rotation</span>
                <Badge tone="success">Active</Badge>
              </li>
              <li className="flex items-center justify-between">
                <span>Multi-business membership & RBAC ({user?.activeRole ?? 'NONE'})</span>
                <Badge tone="success">Enforced</Badge>
              </li>
              <li className="flex items-center justify-between">
                <span>Product CRUD, Billing & AI Modules</span>
                <Badge tone="neutral">Phase 3–5</Badge>
              </li>
            </ul>
          </CardBody>
        </Card>
      </div>
    </div>
  );
}
