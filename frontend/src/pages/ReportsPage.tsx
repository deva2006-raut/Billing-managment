import { BarChart3, Boxes, FileText, TrendingUp, Users } from 'lucide-react';
import { useCallback, useEffect, useState } from 'react';
import { DateRangeFilterBar } from '../components/analytics/DateRangeFilterBar';
import {
  CustomerReportPanel,
  GstReportPanel,
  InventoryReportPanel,
} from '../components/reports/GstInventoryCustomerTabs';
import {
  ProfitExpenseReportPanel,
  SalesReportPanel,
} from '../components/reports/SalesAndProfitTabs';
import { Button } from '../components/ui/Button';
import { Card, CardBody } from '../components/ui/Card';
import { PageHeader } from '../components/ui/PageHeader';
import { useAuth } from '../context/AuthContext';
import { extractErrorMessage } from '../lib/formatters';
import {
  fetchCustomerAnalytics,
  fetchExpenseAnalytics,
  fetchGstAnalytics,
  fetchInventoryAnalytics,
  fetchProfitAnalytics,
  fetchRevenueTrends,
  fetchSalesAnalytics,
  fetchTopProducts,
  type CustomerAnalyticsDto,
  type DateRangeParams,
  type ExpenseAnalyticsDto,
  type GstAnalyticsDto,
  type InventoryAnalyticsDto,
  type ProfitAnalyticsDto,
  type RevenueTrendsDto,
  type SalesAnalyticsDto,
  type TopProductsAnalyticsDto,
} from '../services/analyticsService';

type ReportTab = 'sales' | 'profit' | 'gst' | 'inventory' | 'customers';

const TABS: Array<{ id: ReportTab; label: string; icon: typeof BarChart3; financialOnly: boolean }> = [
  { id: 'sales', label: 'Sales Analytics', icon: BarChart3, financialOnly: true },
  { id: 'profit', label: 'Profit & Expenses', icon: TrendingUp, financialOnly: true },
  { id: 'gst', label: 'GST Reports', icon: FileText, financialOnly: true },
  { id: 'inventory', label: 'Inventory Analytics', icon: Boxes, financialOnly: false },
  { id: 'customers', label: 'Customer Analytics', icon: Users, financialOnly: true },
];

export function ReportsPage() {
  const { user, isInitializing } = useAuth();
  const isFinancialRole = user?.activeRole === 'OWNER' || user?.activeRole === 'ADMIN';

  const [activeTab, setActiveTab] = useState<ReportTab>(() =>
    user && !isFinancialRole ? 'inventory' : 'sales',
  );
  const [dateParams, setDateParams] = useState<DateRangeParams>({ preset: 'THIS_MONTH' });
  const [topProdPage, setTopProdPage] = useState(0);
  const [gstPage, setGstPage] = useState(0);
  const [custPage, setCustPage] = useState(0);

  const [sales, setSales] = useState<SalesAnalyticsDto | null>(null);
  const [trends, setTrends] = useState<RevenueTrendsDto | null>(null);
  const [topProducts, setTopProducts] = useState<TopProductsAnalyticsDto | null>(null);
  const [profit, setProfit] = useState<ProfitAnalyticsDto | null>(null);
  const [expenses, setExpenses] = useState<ExpenseAnalyticsDto | null>(null);
  const [gst, setGst] = useState<GstAnalyticsDto | null>(null);
  const [inventory, setInventory] = useState<InventoryAnalyticsDto | null>(null);
  const [customers, setCustomers] = useState<CustomerAnalyticsDto | null>(null);

  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);

  const availableTabs = TABS.filter((t) => !t.financialOnly || isFinancialRole);

  useEffect(() => {
    if (!isInitializing && user && !isFinancialRole && activeTab !== 'inventory') {
      setActiveTab('inventory');
    }
  }, [isInitializing, user, isFinancialRole, activeTab]);

  const loadActiveTab = useCallback(async () => {
    if (isInitializing || !user) {
      return;
    }
    if (!isFinancialRole && activeTab !== 'inventory') {
      return;
    }
    setIsLoading(true);
    setLoadError(null);
    try {
      if (activeTab === 'sales' && isFinancialRole) {
        const [salesRes, trendsRes, topRes] = await Promise.all([
          fetchSalesAnalytics(dateParams),
          fetchRevenueTrends({ ...dateParams, granularity: 'DAILY' }),
          fetchTopProducts({ ...dateParams, page: topProdPage, size: 10 }),
        ]);
        setSales(salesRes);
        setTrends(trendsRes);
        setTopProducts(topRes);
      } else if (activeTab === 'profit' && isFinancialRole) {
        const [profitRes, expRes] = await Promise.all([
          fetchProfitAnalytics(dateParams),
          fetchExpenseAnalytics(dateParams),
        ]);
        setProfit(profitRes);
        setExpenses(expRes);
      } else if (activeTab === 'gst' && isFinancialRole) {
        const gstRes = await fetchGstAnalytics({ ...dateParams, page: gstPage, size: 15 });
        setGst(gstRes);
      } else if (activeTab === 'inventory') {
        const invRes = await fetchInventoryAnalytics(dateParams);
        setInventory(invRes);
      } else if (activeTab === 'customers' && isFinancialRole) {
        const custRes = await fetchCustomerAnalytics({ ...dateParams, page: custPage, size: 15 });
        setCustomers(custRes);
      }
    } catch (err) {
      setLoadError(extractErrorMessage(err, 'Failed to load analytics report.'));
    } finally {
      setIsLoading(false);
    }
  }, [activeTab, dateParams, topProdPage, gstPage, custPage, isFinancialRole, isInitializing, user]);

  useEffect(() => {
    void loadActiveTab();
  }, [loadActiveTab]);

  return (
    <div className="space-y-6">
      <PageHeader
        title="Reports & Business Analytics"
        subtitle="Authoritative sales, GST, profit & expense, inventory, and customer intelligence with PDF/XLSX exports."
      />

      <Card>
        <CardBody className="space-y-4">
          <div className="flex flex-wrap gap-2 border-b border-slate-200 pb-3" role="tablist">
            {availableTabs.map((tab) => {
              const Icon = tab.icon;
              const isSelected = activeTab === tab.id;
              return (
                <button
                  key={tab.id}
                  type="button"
                  role="tab"
                  aria-selected={isSelected}
                  onClick={() => setActiveTab(tab.id)}
                  className={`inline-flex items-center gap-2 rounded-lg px-3.5 py-2 text-xs font-semibold transition-colors ${
                    isSelected
                      ? 'bg-brand-600 text-white shadow-sm'
                      : 'border border-slate-200 bg-slate-50 text-slate-700 hover:bg-slate-100'
                  }`}
                >
                  <Icon className="h-4 w-4" aria-hidden="true" />
                  <span>{tab.label}</span>
                </button>
              );
            })}
          </div>

          <DateRangeFilterBar
            value={dateParams}
            onChange={(next) => {
              setTopProdPage(0);
              setGstPage(0);
              setCustPage(0);
              setDateParams(next);
            }}
          />
        </CardBody>
      </Card>

      {loadError && (
        <div
          role="alert"
          className="flex items-center justify-between rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800"
        >
          <span>{loadError}</span>
          <Button variant="secondary" onClick={() => void loadActiveTab()}>
            Retry
          </Button>
        </div>
      )}

      {isLoading ? (
        <Card>
          <CardBody className="py-12 text-center text-sm text-slate-500">
            Loading report data...
          </CardBody>
        </Card>
      ) : (
        <>
          {activeTab === 'sales' && sales && (
            <SalesReportPanel
              sales={sales}
              trends={trends}
              topProducts={topProducts}
              dateParams={dateParams}
              onProductPageChange={setTopProdPage}
            />
          )}
          {activeTab === 'profit' && profit && expenses && (
            <ProfitExpenseReportPanel
              profit={profit}
              expenses={expenses}
              dateParams={dateParams}
              onReload={loadActiveTab}
            />
          )}
          {activeTab === 'gst' && gst && (
            <GstReportPanel gst={gst} dateParams={dateParams} onPageChange={setGstPage} />
          )}
          {activeTab === 'inventory' && inventory && (
            <InventoryReportPanel inventory={inventory} dateParams={dateParams} />
          )}
          {activeTab === 'customers' && customers && (
            <CustomerReportPanel
              customers={customers}
              dateParams={dateParams}
              onPageChange={setCustPage}
            />
          )}
        </>
      )}
    </div>
  );
}
