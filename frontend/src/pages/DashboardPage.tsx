import {
  AlertTriangle,
  ArrowDownRight,
  ArrowUpRight,
  Database,
  DollarSign,
  FileText,
  Package,
  RefreshCw,
  Server,
  ShoppingCart,
  TrendingUp,
  Users,
} from 'lucide-react';
import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { DateRangeFilterBar } from '../components/analytics/DateRangeFilterBar';
import { DonutBreakdownChart } from '../components/charts/DonutBreakdownChart';
import { TrendLineChart } from '../components/charts/TrendLineChart';
import type { AppHealthContext } from '../components/layout/AppShell';
import { Badge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { Card, CardBody, CardHeader } from '../components/ui/Card';
import { PageHeader } from '../components/ui/PageHeader';
import { StatusIndicator } from '../components/ui/StatusIndicator';
import { useAuth } from '../context/AuthContext';
import { extractErrorMessage, formatCurrency } from '../lib/formatters';
import {
  fetchAnalyticsOverview,
  fetchCustomerAnalytics,
  fetchInventoryAnalytics,
  fetchRevenueTrends,
  type AnalyticsOverviewDto,
  type CustomerAnalyticsDto,
  type DateRangeParams,
  type InventoryAnalyticsDto,
  type RevenueTrendsDto,
} from '../services/analyticsService';

interface DashboardPageProps {
  healthCtx: AppHealthContext;
}

const STATUS_SLICE_COLORS: Record<string, string> = {
  PAID: '#10b981',
  PARTIALLY_PAID: '#f59e0b',
  ISSUED: '#4f46e5',
  DRAFT: '#94a3b8',
  CANCELLED: '#ef4444',
  VOID: '#64748b',
};

export function DashboardPage({ healthCtx }: DashboardPageProps) {
  const { health, state, error, refresh } = healthCtx;
  const { user, isInitializing } = useAuth();
  const activeMembership = user?.memberships.find((m) => m.businessId === user.activeBusinessId);
  const isFinancialRole = user?.activeRole === 'OWNER' || user?.activeRole === 'ADMIN';
  const currencyCode = activeMembership?.currencyCode ?? 'USD';

  const [dateParams, setDateParams] = useState<DateRangeParams>({ preset: 'THIS_MONTH' });
  const [overview, setOverview] = useState<AnalyticsOverviewDto | null>(null);
  const [trends, setTrends] = useState<RevenueTrendsDto | null>(null);
  const [inventory, setInventory] = useState<InventoryAnalyticsDto | null>(null);
  const [customers, setCustomers] = useState<CustomerAnalyticsDto | null>(null);
  const [isLoadingAnalytics, setIsLoadingAnalytics] = useState(true);
  const [analyticsError, setAnalyticsError] = useState<string | null>(null);

  const loadAnalytics = useCallback(async () => {
    if (isInitializing || !user) {
      return;
    }
    setIsLoadingAnalytics(true);
    setAnalyticsError(null);
    try {
      if (isFinancialRole) {
        const [ov, tr, inv, cust] = await Promise.all([
          fetchAnalyticsOverview(dateParams),
          fetchRevenueTrends({ ...dateParams, granularity: 'DAILY' }),
          fetchInventoryAnalytics(dateParams),
          fetchCustomerAnalytics({ ...dateParams, page: 0, size: 5 }),
        ]);
        setOverview(ov);
        setTrends(tr);
        setInventory(inv);
        setCustomers(cust);
      } else {
        const inv = await fetchInventoryAnalytics(dateParams);
        setOverview(null);
        setTrends(null);
        setCustomers(null);
        setInventory(inv);
      }
    } catch (err) {
      setAnalyticsError(extractErrorMessage(err, 'Unable to load business analytics.'));
    } finally {
      setIsLoadingAnalytics(false);
    }
  }, [dateParams, isFinancialRole, isInitializing, user]);

  useEffect(() => {
    void loadAnalytics();
  }, [loadAnalytics]);

  const activeCurrency = overview?.currencyCode ?? inventory?.currencyCode ?? currencyCode;

  return (
    <div className="space-y-6">
      <PageHeader
        title="Platform Dashboard"
        subtitle={
          activeMembership
            ? `Active Workspace: ${activeMembership.businessName} (${activeMembership.role})`
            : 'SmartBiz Business Intelligence'
        }
        actions={
          <div className="flex flex-wrap items-center gap-2">
            <Button
              variant="secondary"
              onClick={() => {
                void refresh();
                void loadAnalytics();
              }}
              disabled={state === 'checking' || isLoadingAnalytics}
            >
              <RefreshCw
                className={`h-4 w-4 ${state === 'checking' || isLoadingAnalytics ? 'animate-spin' : ''}`}
              />
              <span>Refresh</span>
            </Button>
          </div>
        }
      />

      <Card>
        <CardBody className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <DateRangeFilterBar value={dateParams} onChange={setDateParams} />
          {overview && (
            <p className="text-xs text-slate-500">
              Period: <span className="font-medium text-slate-700">{overview.period.fromDate}</span> to{' '}
              <span className="font-medium text-slate-700">{overview.period.toDate}</span> (vs{' '}
              {overview.period.previousFromDate} – {overview.period.previousToDate})
            </p>
          )}
        </CardBody>
      </Card>

      {analyticsError && (
        <div
          role="alert"
          className="flex items-center justify-between rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800"
        >
          <span>{analyticsError}</span>
          <Button variant="secondary" onClick={() => void loadAnalytics()}>
            Retry
          </Button>
        </div>
      )}

      {!isFinancialRole && (
        <div className="rounded-xl border border-slate-200 bg-slate-50 px-4 py-3 text-xs text-slate-700">
          Financial revenue, expense, and profit KPIs are restricted to <strong>OWNER</strong> and{' '}
          <strong>ADMIN</strong> roles. Operational stock visibility is shown below.
        </div>
      )}

      {isLoadingAnalytics ? (
        <Card>
          <CardBody className="py-10 text-center text-sm text-slate-500">
            Loading analytics overview...
          </CardBody>
        </Card>
      ) : (
        <>
          {isFinancialRole && overview && (
            <>
              <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
                <Card>
                  <CardBody className="flex items-start justify-between">
                    <div>
                      <p className="text-xs font-medium uppercase tracking-wide text-slate-500">
                        Total Sales (Incl. Tax)
                      </p>
                      <p className="mt-1.5 text-2xl font-bold text-slate-900">
                        {formatCurrency(overview.totalSales, activeCurrency)}
                      </p>
                      <div className="mt-1 flex items-center gap-1 text-xs">
                        {overview.salesGrowthPercent !== null ? (
                          <span
                            className={`inline-flex items-center font-medium ${
                              overview.salesGrowthPercent >= 0 ? 'text-emerald-700' : 'text-rose-700'
                            }`}
                          >
                            {overview.salesGrowthPercent >= 0 ? (
                              <ArrowUpRight className="h-3.5 w-3.5" />
                            ) : (
                              <ArrowDownRight className="h-3.5 w-3.5" />
                            )}
                            {overview.salesGrowthPercent}% vs prev
                          </span>
                        ) : (
                          <span className="text-slate-500">
                            Prev: {formatCurrency(overview.previousTotalSales, activeCurrency)}
                          </span>
                        )}
                      </div>
                    </div>
                    <div className="rounded-lg bg-brand-50 p-2.5 text-brand-600">
                      <ShoppingCart className="h-5 w-5" aria-hidden="true" />
                    </div>
                  </CardBody>
                </Card>

                <Card>
                  <CardBody className="flex items-start justify-between">
                    <div>
                      <p className="text-xs font-medium uppercase tracking-wide text-slate-500">
                        Net Revenue (Excl. Tax)
                      </p>
                      <p className="mt-1.5 text-2xl font-bold text-slate-900">
                        {formatCurrency(overview.totalRevenue, activeCurrency)}
                      </p>
                      <p className="mt-1 text-xs text-slate-500">
                        GST collected: {formatCurrency(overview.taxCollected, activeCurrency)}
                      </p>
                    </div>
                    <div className="rounded-lg bg-emerald-50 p-2.5 text-emerald-600">
                      <DollarSign className="h-5 w-5" aria-hidden="true" />
                    </div>
                  </CardBody>
                </Card>

                <Card>
                  <CardBody className="flex items-start justify-between">
                    <div>
                      <p className="text-xs font-medium uppercase tracking-wide text-slate-500">
                        Active Expenses
                      </p>
                      <p className="mt-1.5 text-2xl font-bold text-slate-900">
                        {formatCurrency(overview.totalExpenses, activeCurrency)}
                      </p>
                      <p className="mt-1 text-xs text-slate-500">
                        Avg order: {formatCurrency(overview.averageOrderValue, activeCurrency)}
                      </p>
                    </div>
                    <div className="rounded-lg bg-amber-50 p-2.5 text-amber-600">
                      <FileText className="h-5 w-5" aria-hidden="true" />
                    </div>
                  </CardBody>
                </Card>

                <Card>
                  <CardBody className="flex items-start justify-between">
                    <div>
                      <p className="text-xs font-medium uppercase tracking-wide text-slate-500">
                        Net Profit
                      </p>
                      {overview.profitAvailable && overview.netProfit !== null ? (
                        <>
                          <p
                            className={`mt-1.5 text-2xl font-bold ${
                              overview.netProfit >= 0 ? 'text-emerald-700' : 'text-rose-700'
                            }`}
                          >
                            {formatCurrency(overview.netProfit, activeCurrency)}
                          </p>
                          <p className="mt-1 text-xs text-slate-500">
                            Gross: {formatCurrency(overview.grossProfit ?? 0, activeCurrency)}
                          </p>
                        </>
                      ) : (
                        <>
                          <p className="mt-1.5 text-lg font-semibold text-amber-700">Unavailable</p>
                          <p className="mt-1 text-xs text-amber-700">
                            Cost coverage: {overview.costCoveragePercent}%
                          </p>
                        </>
                      )}
                    </div>
                    <div className="rounded-lg bg-indigo-50 p-2.5 text-indigo-600">
                      <TrendingUp className="h-5 w-5" aria-hidden="true" />
                    </div>
                  </CardBody>
                </Card>
              </div>

              {!overview.profitAvailable && overview.profitUnavailableReason && (
                <div
                  role="note"
                  className="flex items-start gap-2.5 rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-xs text-amber-900"
                >
                  <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" />
                  <div>
                    <span className="font-semibold">Historical Profit Unavailable: </span>
                    <span>{overview.profitUnavailableReason}</span>
                  </div>
                </div>
              )}

              <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
                <Card>
                  <CardBody>
                    <p className="text-xs font-medium text-slate-500">Invoices Issued</p>
                    <p className="mt-1 text-xl font-semibold text-slate-900">
                      {overview.totalInvoices}
                    </p>
                    <p className="mt-0.5 text-xs text-slate-500">
                      {overview.cancelledInvoices} cancelled excluded
                    </p>
                  </CardBody>
                </Card>
                <Card>
                  <CardBody>
                    <p className="text-xs font-medium text-slate-500">Paid / Pending</p>
                    <p className="mt-1 text-xl font-semibold text-emerald-700">
                      {formatCurrency(overview.paidAmount, activeCurrency)}
                    </p>
                    <p className="mt-0.5 text-xs text-amber-700">
                      Pending: {formatCurrency(overview.pendingAmount, activeCurrency)}
                    </p>
                  </CardBody>
                </Card>
                <Card>
                  <CardBody className="flex items-start justify-between">
                    <div>
                      <p className="text-xs font-medium text-slate-500">Total Customers</p>
                      <p className="mt-1 text-xl font-semibold text-slate-900">
                        {customers?.totalActiveCustomers ?? 0}
                      </p>
                      <p className="mt-0.5 text-xs text-slate-500">
                        {customers?.customersWithOrdersInPeriod ?? 0} ordered in period
                      </p>
                    </div>
                    <Users className="h-5 w-5 text-slate-400" aria-hidden="true" />
                  </CardBody>
                </Card>
                <Card>
                  <CardBody className="flex items-start justify-between">
                    <div>
                      <p className="text-xs font-medium text-slate-500">Low / Out-of-Stock</p>
                      <p className="mt-1 text-xl font-semibold text-amber-700">
                        {inventory ? inventory.lowStockCount + inventory.outOfStockCount : 0}
                      </p>
                      <p className="mt-0.5 text-xs text-slate-500">
                        {inventory?.outOfStockCount ?? 0} out of stock
                      </p>
                    </div>
                    <Package className="h-5 w-5 text-slate-400" aria-hidden="true" />
                  </CardBody>
                </Card>
              </div>

              <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
                <Card className="lg:col-span-7">
                  <CardHeader className="flex items-center justify-between">
                    <div>
                      <h3 className="text-sm font-semibold text-slate-900">
                        Revenue vs Expenses Trend
                      </h3>
                      <p className="text-xs text-slate-500">
                        Daily net taxable revenue and active operating expenses.
                      </p>
                    </div>
                    <Link
                      to="/reports"
                      className="text-xs font-medium text-brand-600 hover:text-brand-700"
                    >
                      Open Reports
                    </Link>
                  </CardHeader>
                  <CardBody>
                    <TrendLineChart
                      title="Revenue vs Expenses Trend"
                      labels={(trends?.points ?? []).map((p) => p.label)}
                      series={[
                        {
                          id: 'rev',
                          label: 'Net Revenue',
                          color: '#4f46e5',
                          values: (trends?.points ?? []).map((p) => p.netRevenue),
                        },
                        {
                          id: 'exp',
                          label: 'Expenses',
                          color: '#f59e0b',
                          values: (trends?.points ?? []).map((p) => p.expenses),
                        },
                      ]}
                      valueFormatter={(v) => formatCurrency(v, activeCurrency)}
                      emptyMessage="No sales or expense entries recorded in this date range."
                    />
                  </CardBody>
                </Card>

                <Card className="lg:col-span-5">
                  <CardHeader>
                    <h3 className="text-sm font-semibold text-slate-900">
                      Invoice Status Distribution
                    </h3>
                    <p className="text-xs text-slate-500">
                      Invoice values grouped by lifecycle & payment state.
                    </p>
                  </CardHeader>
                  <CardBody>
                    <DonutBreakdownChart
                      title="Invoice Status Distribution"
                      slices={overview.paymentStatusDistribution.map((s) => ({
                        label: `${s.status} (${s.invoiceCount})`,
                        value: s.amount,
                        color: STATUS_SLICE_COLORS[s.status] ?? '#64748b',
                      }))}
                      valueFormatter={(v) => formatCurrency(v, activeCurrency)}
                      emptyMessage="No invoices issued in the selected range."
                    />
                  </CardBody>
                </Card>
              </div>
            </>
          )}

          {!isFinancialRole && inventory && (
            <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
              <Card>
                <CardBody>
                  <p className="text-xs font-medium text-slate-500">Active Products</p>
                  <p className="mt-1 text-2xl font-semibold text-slate-900">
                    {inventory.totalActiveProducts}
                  </p>
                </CardBody>
              </Card>
              <Card>
                <CardBody>
                  <p className="text-xs font-medium text-slate-500">Low-Stock Products</p>
                  <p className="mt-1 text-2xl font-semibold text-amber-600">
                    {inventory.lowStockCount}
                  </p>
                </CardBody>
              </Card>
              <Card>
                <CardBody>
                  <p className="text-xs font-medium text-slate-500">Out-of-Stock Products</p>
                  <p className="mt-1 text-2xl font-semibold text-rose-600">
                    {inventory.outOfStockCount}
                  </p>
                </CardBody>
              </Card>
            </div>
          )}
        </>
      )}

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
              <Database className="h-4 w-4 text-brand-600" aria-hidden="true" />
              <h3 className="text-sm font-semibold text-slate-900">Platform Capabilities</h3>
            </div>
            <Badge tone="success">Phase 1–5 Active</Badge>
          </CardHeader>
          <CardBody>
            <ul className="space-y-2.5 text-sm text-slate-600">
              <li className="flex items-center justify-between">
                <span>Multi-tenant Auth, RBAC & Flyway V5 Schema</span>
                <Badge tone="success">Active</Badge>
              </li>
              <li className="flex items-center justify-between">
                <span>POS Checkout, GST Invoices & PDF Exports</span>
                <Badge tone="success">Verified</Badge>
              </li>
              <li className="flex items-center justify-between">
                <span>Analytics, Financial Exports & AI Intelligence</span>
                <Badge tone="brand">Enabled</Badge>
              </li>
            </ul>
          </CardBody>
        </Card>
      </div>
    </div>
  );
}
