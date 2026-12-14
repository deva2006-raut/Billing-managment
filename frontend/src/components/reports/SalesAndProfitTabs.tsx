import { AlertTriangle } from 'lucide-react';
import { useState } from 'react';
import type {
  DateRangeParams,
  ExpenseAnalyticsDto,
  ProfitAnalyticsDto,
  RevenueTrendsDto,
  SalesAnalyticsDto,
  TopProductsAnalyticsDto,
} from '../../services/analyticsService';
import { formatCurrency } from '../../lib/formatters';
import { ExpensesPage } from '../../pages/ExpensesPage';
import { ExportReportButtons } from '../analytics/ExportReportButtons';
import { BarComparisonChart } from '../charts/BarComparisonChart';
import { DonutBreakdownChart } from '../charts/DonutBreakdownChart';
import { TrendLineChart } from '../charts/TrendLineChart';
import { Badge } from '../ui/Badge';
import { Card, CardBody, CardHeader } from '../ui/Card';
import { PaginationBar } from '../ui/PaginationBar';

const CAT_COLORS = ['#4f46e5', '#10b981', '#f59e0b', '#ec4899', '#06b6d4', '#64748b'];

export function SalesReportPanel({
  sales,
  trends,
  topProducts,
  dateParams,
  onProductPageChange,
}: {
  sales: SalesAnalyticsDto;
  trends: RevenueTrendsDto | null;
  topProducts: TopProductsAnalyticsDto | null;
  dateParams: DateRangeParams;
  onProductPageChange: (nextPage: number) => void;
}) {
  const [bucketMode, setBucketMode] = useState<'DAILY' | 'MONTHLY'>('DAILY');
  const currency = sales.currencyCode;
  const buckets = bucketMode === 'MONTHLY' ? sales.monthlySales : sales.dailySales;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="inline-flex rounded-lg border border-slate-300 bg-white p-0.5 text-xs">
          {(['DAILY', 'MONTHLY'] as const).map((mode) => (
            <button
              key={mode}
              type="button"
              onClick={() => setBucketMode(mode)}
              className={`rounded-md px-3 py-1 font-medium ${
                bucketMode === mode ? 'bg-brand-600 text-white' : 'text-slate-600 hover:bg-slate-50'
              }`}
            >
              {mode === 'DAILY' ? 'Daily Sales' : 'Monthly Sales'}
            </button>
          ))}
        </div>
        <ExportReportButtons reportType="sales" dateParams={dateParams} labelPrefix="Sales" />
      </div>

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <Card>
          <CardBody>
            <p className="text-xs font-medium text-slate-500">Total Sales (Incl. Tax)</p>
            <p className="mt-1 text-2xl font-bold text-slate-900">
              {formatCurrency(sales.totalSales, currency)}
            </p>
            <p className="mt-1 text-xs text-slate-500">
              {sales.salesGrowthPercent !== null
                ? `${sales.salesGrowthPercent}% vs previous period`
                : `Prev: ${formatCurrency(sales.previousTotalSales, currency)}`}
            </p>
          </CardBody>
        </Card>
        <Card>
          <CardBody>
            <p className="text-xs font-medium text-slate-500">Net Taxable Revenue</p>
            <p className="mt-1 text-2xl font-bold text-slate-900">
              {formatCurrency(sales.netRevenue, currency)}
            </p>
            <p className="mt-1 text-xs text-slate-500">
              Discounts: {formatCurrency(sales.discountAmount, currency)}
            </p>
          </CardBody>
        </Card>
        <Card>
          <CardBody>
            <p className="text-xs font-medium text-slate-500">Average Order Value</p>
            <p className="mt-1 text-2xl font-bold text-slate-900">
              {formatCurrency(sales.averageOrderValue, currency)}
            </p>
            <p className="mt-1 text-xs text-slate-500">{sales.totalInvoices} revenue invoices</p>
          </CardBody>
        </Card>
        <Card>
          <CardBody>
            <p className="text-xs font-medium text-slate-500">Invoice Breakdown</p>
            <p className="mt-1 text-sm font-semibold text-slate-900">
              {sales.paidInvoices} Paid • {sales.partiallyPaidInvoices} Partial • {sales.unpaidIssuedInvoices} Open
            </p>
            <p className="mt-1 text-xs text-rose-600">
              {sales.cancelledInvoices} Cancelled ({formatCurrency(sales.cancelledSalesAmount, currency)})
            </p>
          </CardBody>
        </Card>
      </div>

      <div className="grid gap-6 lg:grid-cols-12">
        <Card className="lg:col-span-7">
          <CardHeader>
            <h3 className="text-sm font-semibold text-slate-900">
              {bucketMode === 'MONTHLY' ? 'Monthly' : 'Daily'} Sales Trend
            </h3>
          </CardHeader>
          <CardBody>
            <TrendLineChart
              title="Sales Revenue Trend"
              labels={
                bucketMode === 'DAILY' && trends
                  ? trends.points.map((p) => p.label)
                  : buckets.map((b) => b.periodLabel)
              }
              series={[
                {
                  id: 'net',
                  label: 'Net Revenue',
                  color: '#4f46e5',
                  values:
                    bucketMode === 'DAILY' && trends
                      ? trends.points.map((p) => p.netRevenue)
                      : buckets.map((b) => b.netRevenue),
                },
                {
                  id: 'gross',
                  label: 'Gross Sales',
                  color: '#10b981',
                  values:
                    bucketMode === 'DAILY' && trends
                      ? trends.points.map((p) => p.grossSales)
                      : buckets.map((b) => b.grossSales),
                },
              ]}
              valueFormatter={(v) => formatCurrency(v, currency)}
            />
          </CardBody>
        </Card>

        <Card className="lg:col-span-5">
          <CardHeader>
            <h3 className="text-sm font-semibold text-slate-900">Best-Performing Categories</h3>
          </CardHeader>
          <CardBody>
            {sales.categoryPerformance.length === 0 ? (
              <p className="py-10 text-center text-xs text-slate-500">
                No category sales in the selected period.
              </p>
            ) : (
              <ul className="space-y-2.5 text-sm">
                {sales.categoryPerformance.map((cat) => (
                  <li
                    key={cat.categoryName}
                    className="flex items-center justify-between border-b border-slate-100 pb-2 last:border-0"
                  >
                    <div>
                      <p className="font-medium text-slate-900">{cat.categoryName}</p>
                      <p className="text-xs text-slate-500">{cat.unitsSold} units sold</p>
                    </div>
                    <span className="font-semibold text-slate-900">
                      {formatCurrency(cat.netRevenue, currency)}
                    </span>
                  </li>
                ))}
              </ul>
            )}
          </CardBody>
        </Card>
      </div>

      {topProducts && (
        <Card>
          <CardHeader>
            <h3 className="text-sm font-semibold text-slate-900">Top-Selling Products</h3>
          </CardHeader>
          {topProducts.products.content.length === 0 ? (
            <CardBody className="py-8 text-center text-xs text-slate-500">
              No product sales recorded in this period.
            </CardBody>
          ) : (
            <>
              <div className="overflow-x-auto">
                <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
                  <thead className="bg-slate-50 text-xs font-semibold uppercase text-slate-500">
                    <tr>
                      <th className="px-4 py-3">Product</th>
                      <th className="px-4 py-3">Category</th>
                      <th className="px-4 py-3 text-right">Units</th>
                      <th className="px-4 py-3 text-right">Net Revenue</th>
                      <th className="px-4 py-3 text-right">Gross Profit</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-200 bg-white">
                    {topProducts.products.content.map((item) => (
                      <tr key={item.productId}>
                        <td className="px-4 py-3">
                          <div className="font-medium text-slate-900">{item.productName}</div>
                          <div className="font-mono text-xs text-slate-500">{item.sku ?? '—'}</div>
                        </td>
                        <td className="px-4 py-3 text-slate-600">{item.categoryName}</td>
                        <td className="px-4 py-3 text-right font-medium text-slate-900">
                          {item.unitsSold}
                        </td>
                        <td className="px-4 py-3 text-right font-semibold text-slate-900">
                          {formatCurrency(item.netRevenue, currency)}
                        </td>
                        <td className="px-4 py-3 text-right">
                          {item.profitAvailable && item.grossProfit !== null ? (
                            <span className="font-medium text-emerald-700">
                              {formatCurrency(item.grossProfit, currency)}
                            </span>
                          ) : (
                            <Badge tone="warning">Unavailable</Badge>
                          )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              <PaginationBar
                page={topProducts.products.page}
                totalPages={topProducts.products.totalPages}
                totalElements={topProducts.products.totalElements}
                size={topProducts.products.size}
                onPageChange={onProductPageChange}
              />
            </>
          )}
        </Card>
      )}
    </div>
  );
}

export function ProfitExpenseReportPanel({
  profit,
  expenses,
  dateParams,
  onReload,
}: {
  profit: ProfitAnalyticsDto;
  expenses: ExpenseAnalyticsDto;
  dateParams: DateRangeParams;
  onReload: () => Promise<void> | void;
}) {
  const currency = profit.currencyCode;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-end gap-2">
        <ExportReportButtons reportType="profit" dateParams={dateParams} labelPrefix="Profit" />
        <ExportReportButtons reportType="expenses" dateParams={dateParams} labelPrefix="Expense" />
      </div>

      {!profit.profitAvailable && profit.profitUnavailableReason && (
        <div
          role="note"
          className="flex items-start gap-2.5 rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-xs text-amber-900"
        >
          <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" />
          <div>
            <p className="font-semibold">
              Profit Metrics Unavailable (Cost Coverage: {profit.costCoveragePercent}%)
            </p>
            <p className="mt-0.5">{profit.profitUnavailableReason}</p>
          </div>
        </div>
      )}

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-5">
        <Card>
          <CardBody>
            <p className="text-xs font-medium text-slate-500">Net Revenue</p>
            <p className="mt-1 text-xl font-bold text-slate-900">
              {formatCurrency(profit.netRevenue, currency)}
            </p>
          </CardBody>
        </Card>
        <Card>
          <CardBody>
            <p className="text-xs font-medium text-slate-500">COGS</p>
            <p className="mt-1 text-xl font-bold text-slate-900">
              {profit.profitAvailable && profit.cogs !== null
                ? formatCurrency(profit.cogs, currency)
                : 'Unavailable'}
            </p>
            <p className="mt-0.5 text-xs text-slate-500">
              Coverage: {profit.costCoveragePercent}%
            </p>
          </CardBody>
        </Card>
        <Card>
          <CardBody>
            <p className="text-xs font-medium text-slate-500">Gross Profit</p>
            <p className="mt-1 text-xl font-bold text-slate-900">
              {profit.profitAvailable && profit.grossProfit !== null
                ? formatCurrency(profit.grossProfit, currency)
                : 'Unavailable'}
            </p>
            {profit.grossMarginPercent !== null && (
              <p className="mt-0.5 text-xs text-slate-500">Margin: {profit.grossMarginPercent}%</p>
            )}
          </CardBody>
        </Card>
        <Card>
          <CardBody>
            <p className="text-xs font-medium text-slate-500">Active Expenses</p>
            <p className="mt-1 text-xl font-bold text-amber-700">
              {formatCurrency(expenses.totalActiveExpenses, currency)}
            </p>
            <p className="mt-0.5 text-xs text-slate-500">
              {expenses.activeExpenseCount} active • {expenses.cancelledExpenseCount} cancelled
            </p>
          </CardBody>
        </Card>
        <Card>
          <CardBody>
            <p className="text-xs font-medium text-slate-500">Net Profit</p>
            <p
              className={`mt-1 text-xl font-bold ${
                profit.profitAvailable && profit.netProfit !== null
                  ? profit.netProfit >= 0
                    ? 'text-emerald-700'
                    : 'text-rose-700'
                  : 'text-amber-700'
              }`}
            >
              {profit.profitAvailable && profit.netProfit !== null
                ? formatCurrency(profit.netProfit, currency)
                : 'Unavailable'}
            </p>
            {profit.netMarginPercent !== null && (
              <p className="mt-0.5 text-xs text-slate-500">Margin: {profit.netMarginPercent}%</p>
            )}
          </CardBody>
        </Card>
      </div>

      <div className="grid gap-6 lg:grid-cols-12">
        <Card className="lg:col-span-7">
          <CardHeader>
            <h3 className="text-sm font-semibold text-slate-900">
              Monthly Revenue vs Expenses & Profit
            </h3>
          </CardHeader>
          <CardBody>
            <BarComparisonChart
              title="Monthly Revenue vs Expenses and Net Profit"
              labels={profit.monthlyComparison.map((m) => m.monthLabel)}
              series={[
                {
                  id: 'rev',
                  label: 'Net Revenue',
                  color: '#4f46e5',
                  values: profit.monthlyComparison.map((m) => m.netRevenue),
                },
                {
                  id: 'exp',
                  label: 'Expenses',
                  color: '#f59e0b',
                  values: profit.monthlyComparison.map((m) => m.expenses),
                },
                {
                  id: 'net',
                  label: 'Net Profit',
                  color: '#10b981',
                  values: profit.monthlyComparison.map((m) =>
                    m.profitAvailable ? m.netProfit : null,
                  ),
                },
              ]}
              valueFormatter={(v) => formatCurrency(v, currency)}
            />
          </CardBody>
        </Card>

        <Card className="lg:col-span-5">
          <CardHeader>
            <h3 className="text-sm font-semibold text-slate-900">Expense Category Breakdown</h3>
          </CardHeader>
          <CardBody>
            <DonutBreakdownChart
              title="Expense Category Breakdown"
              slices={expenses.categoryBreakdown.map((c, idx) => ({
                label: c.category,
                value: c.totalAmount,
                color: CAT_COLORS[idx % CAT_COLORS.length],
              }))}
              valueFormatter={(v) => formatCurrency(v, currency)}
              emptyMessage="No active expenses recorded in this period."
            />
          </CardBody>
        </Card>
      </div>

      <Card>
        <CardHeader>
          <h3 className="text-sm font-semibold text-slate-900">Financial Calculation Notes</h3>
        </CardHeader>
        <CardBody>
          <ul className="list-disc space-y-1 pl-5 text-xs text-slate-600">
            {profit.methodologyNotes.map((note) => (
              <li key={note}>{note}</li>
            ))}
          </ul>
        </CardBody>
      </Card>

      <Card>
        <CardBody>
          <ExpensesPage embedded onExpenseMutated={onReload} />
        </CardBody>
      </Card>
    </div>
  );
}
