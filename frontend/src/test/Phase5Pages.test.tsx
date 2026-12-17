import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthProvider } from '../context/AuthContext';
import { ToastProvider } from '../context/ToastContext';
import { setAccessToken } from '../lib/apiClient';
import { formatCurrency } from '../lib/formatters';
import { InventoryOperationModal } from '../components/inventory/InventoryOperationModal';
import { Sidebar } from '../components/layout/Sidebar';
import { InventoryReportPanel } from '../components/reports/GstInventoryCustomerTabs';
import { AiInsightsPage } from '../pages/AiInsightsPage';
import { DashboardPage } from '../pages/DashboardPage';
import { ExpensesPage } from '../pages/ExpensesPage';
import { ReportsPage } from '../pages/ReportsPage';
import * as analyticsService from '../services/analyticsService';
import * as authService from '../services/authService';
import * as expenseService from '../services/expenseService';
import * as inventoryService from '../services/inventoryService';

function buildAuth(role: 'OWNER' | 'ADMIN' | 'STAFF'): authService.AuthResponse {
  return {
    accessToken: 'mock-jwt-token',
    tokenType: 'Bearer',
    expiresInSeconds: 900,
    user: {
      id: 'user-1',
      fullName: 'Alice Owner',
      email: 'alice@smartbiz.test',
      activeBusinessId: 'biz-1',
      activeRole: role,
      memberships: [
        {
          membershipId: 'mem-1',
          businessId: 'biz-1',
          businessName: 'Alice Retail',
          currencyCode: 'USD',
          role,
          joinedAt: '2026-12-06T10:00:00Z',
        },
      ],
      createdAt: '2026-12-06T10:00:00Z',
      lastLoginAt: '2026-12-06T10:00:00Z',
    },
  };
}

const PERIOD_META: analyticsService.DateRangeMetadata = {
  preset: 'THIS_MONTH',
  timezone: 'UTC',
  fromDate: '2026-12-01',
  toDate: '2026-12-14',
  previousFromDate: '2026-11-17',
  previousToDate: '2026-11-30',
};

const SAMPLE_OVERVIEW: analyticsService.AnalyticsOverviewDto = {
  currencyCode: 'USD',
  period: PERIOD_META,
  totalRevenue: 1500,
  totalSales: 1770,
  taxCollected: 270,
  totalExpenses: 300,
  cogs: 900,
  grossProfit: 600,
  netProfit: 300,
  profitAvailable: true,
  costCoveragePercent: 100,
  profitUnavailableReason: null,
  averageOrderValue: 590,
  totalInvoices: 3,
  cancelledInvoices: 0,
  paidAmount: 1200,
  pendingAmount: 570,
  cashCollectedInPeriod: 1200,
  previousTotalSales: 1000,
  salesGrowthPercent: 77,
  paymentStatusDistribution: [
    { status: 'PAID', invoiceCount: 2, amount: 1200 },
    { status: 'PARTIALLY_PAID', invoiceCount: 1, amount: 570 },
  ],
};

const SAMPLE_EXPENSE: expenseService.ExpenseDto = {
  id: 'exp-1',
  category: 'Utilities',
  title: 'Fiber Internet',
  amount: 120,
  incurredOn: '2026-12-10',
  notes: 'Monthly office fiber',
  status: 'ACTIVE',
  recordedByUserId: 'user-1',
  recordedByName: 'Alice Owner',
  cancelledAt: null,
  cancelledByUserId: null,
  cancellationReason: null,
  createdAt: '2026-12-10T10:00:00Z',
  updatedAt: '2026-12-10T10:00:00Z',
};

function renderWithProviders(ui: React.ReactNode) {
  return render(
    <MemoryRouter>
      <AuthProvider>
        <ToastProvider>{ui}</ToastProvider>
      </AuthProvider>
    </MemoryRouter>,
  );
}

describe('SmartBiz Phase 5 Milestone 4 Pages', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    setAccessToken(null);
  });

  it('renders live Dashboard KPIs, handles unavailable profit cleanly, and updates on date filters', async () => {
    vi.spyOn(authService, 'refreshAuthSession').mockResolvedValue(buildAuth('OWNER'));
    const overviewSpy = vi
      .spyOn(analyticsService, 'fetchAnalyticsOverview')
      .mockResolvedValueOnce(SAMPLE_OVERVIEW)
      .mockResolvedValueOnce({
        ...SAMPLE_OVERVIEW,
        grossProfit: null,
        netProfit: null,
        cogs: null,
        profitAvailable: false,
        costCoveragePercent: 50,
        profitUnavailableReason: '1 of 2 sold items lack cost snapshots.',
      });
    vi.spyOn(analyticsService, 'fetchRevenueTrends').mockResolvedValue({
      currencyCode: 'USD',
      period: PERIOD_META,
      granularity: 'DAILY',
      points: [
        {
          label: '2026-12-10',
          netRevenue: 1500,
          grossSales: 1770,
          expenses: 300,
          grossProfit: 600,
          netProfit: 300,
          profitAvailable: true,
          invoiceCount: 3,
        },
      ],
    });
    vi.spyOn(analyticsService, 'fetchInventoryAnalytics').mockResolvedValue({
      currencyCode: 'USD',
      period: PERIOD_META,
      totalActiveProducts: 5,
      totalUnitsOnHand: 42,
      lowStockCount: 1,
      outOfStockCount: 1,
      totalRetailValuation: 4000,
      totalCostValuation: 2500,
      productsWithCostCount: 5,
      costValuationCoveragePercent: 100,
      stockInUnitsInPeriod: 20,
      stockOutUnitsInPeriod: 8,
      adjustmentEventsInPeriod: 0,
      returnUnitsInPeriod: 0,
      movementDataSufficient: true,
      movementDataNote: null,
      lowStockProducts: [],
      outOfStockProducts: [],
      fastMovingProducts: [],
      slowMovingProducts: [],
      movementTrends: [],
    });
    vi.spyOn(analyticsService, 'fetchCustomerAnalytics').mockResolvedValue({
      currencyCode: 'USD',
      period: PERIOD_META,
      totalActiveCustomers: 12,
      customersWithOrdersInPeriod: 3,
      repeatCustomersCount: 1,
      oneTimeCustomersCount: 2,
      newCustomersInPeriod: 2,
      returningCustomersInPeriod: 1,
      totalIdentifiedCustomerSpend: 1770,
      walkInSpend: 0,
      averageCustomerOrderValue: 590,
      topCustomers: {
        content: [],
        page: 0,
        size: 5,
        totalElements: 0,
        totalPages: 0,
        first: true,
        last: true,
      },
    });

    renderWithProviders(
      <DashboardPage
        healthCtx={{
          state: 'online',
          health: {
            status: 'UP',
            service: 'smartbiz-backend',
            version: '0.1.0',
            database: 'UP',
            timestamp: '2026-12-14T10:00:00Z',
          },
          error: null,
          refresh: vi.fn().mockResolvedValue(undefined),
        }}
      />,
    );

    await waitFor(() => {
      expect(screen.getAllByText('$1,770.00').length).toBeGreaterThanOrEqual(1);
      expect(screen.getAllByText('$1,500.00').length).toBeGreaterThanOrEqual(1);
      expect(screen.getAllByText('$300.00').length).toBeGreaterThanOrEqual(1);
      expect(screen.getByText('77% vs prev')).toBeInTheDocument();
    });

    // Switch date filter preset to THIS_YEAR -> triggers reload and displays unavailable profit state
    fireEvent.click(screen.getByRole('button', { name: /This Year/i }));

    await waitFor(() => {
      expect(overviewSpy).toHaveBeenLastCalledWith(
        expect.objectContaining({ preset: 'THIS_YEAR' }),
      );
      expect(screen.getByText(/1 of 2 sold items lack cost snapshots\./i)).toBeInTheDocument();
    });
  });

  it('supports Reports tabs (Sales, Profit/Expenses, GST, Inventory, Customers), PDF/XLSX exports, and retry on error', async () => {
    vi.spyOn(authService, 'refreshAuthSession').mockResolvedValue(buildAuth('OWNER'));
    const salesSpy = vi
      .spyOn(analyticsService, 'fetchSalesAnalytics')
      .mockRejectedValueOnce(new Error('Analytics timeout'))
      .mockResolvedValue({
        currencyCode: 'USD',
        period: PERIOD_META,
        totalSales: 1180,
        netRevenue: 1000,
        taxAmount: 180,
        discountAmount: 0,
        averageOrderValue: 1180,
        totalInvoices: 1,
        paidInvoices: 1,
        partiallyPaidInvoices: 0,
        unpaidIssuedInvoices: 0,
        cancelledInvoices: 0,
        cancelledSalesAmount: 0,
        previousTotalSales: 0,
        salesGrowthPercent: null,
        categoryPerformance: [
          { categoryName: 'Electronics', unitsSold: 2, netRevenue: 1000, grossSales: 1180 },
        ],
        dailySales: [
          { periodLabel: '2026-12-12', invoiceCount: 1, netRevenue: 1000, grossSales: 1180, taxAmount: 180 },
        ],
        weeklySales: [],
        monthlySales: [
          { periodLabel: '2026-12', invoiceCount: 1, netRevenue: 1000, grossSales: 1180, taxAmount: 180 },
        ],
      });
    vi.spyOn(analyticsService, 'fetchRevenueTrends').mockResolvedValue({
      currencyCode: 'USD',
      period: PERIOD_META,
      granularity: 'DAILY',
      points: [],
    });
    vi.spyOn(analyticsService, 'fetchTopProducts').mockResolvedValue({
      currencyCode: 'USD',
      period: PERIOD_META,
      products: {
        content: [
          {
            productId: 'p-1',
            productName: 'Monitor 27"',
            sku: 'MON-27',
            categoryName: 'Electronics',
            unitsSold: 2,
            netRevenue: 1000,
            taxAmount: 180,
            grossSales: 1180,
            cogs: 700,
            grossProfit: 300,
            profitAvailable: true,
          },
        ],
        page: 0,
        size: 10,
        totalElements: 1,
        totalPages: 1,
        first: true,
        last: true,
      },
    });
    vi.spyOn(analyticsService, 'fetchGstAnalytics').mockResolvedValue({
      currencyCode: 'USD',
      period: PERIOD_META,
      invoiceCount: 1,
      totalTaxableAmount: 1000,
      totalCgstAmount: 90,
      totalSgstAmount: 90,
      totalIgstAmount: 0,
      totalTaxCollected: 180,
      totalInvoiceAmount: 1180,
      rateSlabBreakdown: [
        { taxRatePercent: 18, taxableAmount: 1000, cgstAmount: 90, sgstAmount: 90, igstAmount: 0, totalTax: 180 },
      ],
      invoices: {
        content: [
          {
            invoiceId: 'inv-1',
            invoiceNumber: 'INV-00001',
            issuedAt: '2026-12-12T10:00:00Z',
            customerName: 'Acme Corp',
            customerGstin: '27AABCU9603R1ZM',
            supplyType: 'INTRA_STATE',
            status: 'PAID',
            taxableAmount: 1000,
            cgstAmount: 90,
            sgstAmount: 90,
            igstAmount: 0,
            taxAmount: 180,
            totalAmount: 1180,
          },
        ],
        page: 0,
        size: 15,
        totalElements: 1,
        totalPages: 1,
        first: true,
        last: true,
      },
    });
    const exportSpy = vi
      .spyOn(analyticsService, 'downloadAnalyticsExport')
      .mockResolvedValue(undefined);

    renderWithProviders(<ReportsPage />);

    await waitFor(() => {
      expect(screen.getByText('Analytics timeout')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Retry/i }));

    await waitFor(() => {
      expect(salesSpy).toHaveBeenCalledTimes(2);
      expect(screen.getByText('Monitor 27"')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Sales PDF/i }));
    await waitFor(() => {
      expect(exportSpy).toHaveBeenCalledWith('sales', 'pdf', { preset: 'THIS_MONTH' });
    });

    fireEvent.click(screen.getByRole('tab', { name: /GST Reports/i }));
    await waitFor(() => {
      expect(screen.getByText('INV-00001')).toBeInTheDocument();
      expect(screen.getAllByText('$180.00').length).toBeGreaterThanOrEqual(1);
    });

    fireEvent.click(screen.getByRole('button', { name: /GST Excel/i }));
    await waitFor(() => {
      expect(exportSpy).toHaveBeenCalledWith('gst', 'xlsx', { preset: 'THIS_MONTH' });
    });
  });

  it('manages Expense create, edit, soft cancel, cancelled-edit block, and STAFF RBAC', async () => {
    vi.spyOn(authService, 'refreshAuthSession').mockResolvedValue(buildAuth('OWNER'));
    vi.spyOn(expenseService, 'listExpenses').mockResolvedValue({
      content: [
        SAMPLE_EXPENSE,
        {
          ...SAMPLE_EXPENSE,
          id: 'exp-cancelled',
          title: 'Old Duplicate',
          status: 'CANCELLED',
          cancellationReason: 'Entered twice',
        },
      ],
      page: 0,
      size: 10,
      totalElements: 2,
      totalPages: 1,
      first: true,
      last: true,
    });
    const createSpy = vi.spyOn(expenseService, 'createExpense').mockResolvedValue(SAMPLE_EXPENSE);
    const updateSpy = vi.spyOn(expenseService, 'updateExpense').mockResolvedValue(SAMPLE_EXPENSE);
    const cancelSpy = vi.spyOn(expenseService, 'cancelExpense').mockResolvedValue({
      ...SAMPLE_EXPENSE,
      status: 'CANCELLED',
      cancellationReason: 'Refunded vendor invoice',
    });

    const { unmount } = renderWithProviders(<ExpensesPage />);

    await waitFor(() => {
      expect(screen.getByText('Fiber Internet')).toBeInTheDocument();
      expect(screen.getByText('Old Duplicate')).toBeInTheDocument();
    });

    // Cancelled expense must NOT render Edit or Cancel buttons
    expect(screen.queryByRole('button', { name: /Edit Old Duplicate/i })).not.toBeInTheDocument();

    // Create expense validation + submit
    fireEvent.click(screen.getByRole('button', { name: /Add Expense/i }));
    fireEvent.change(screen.getByLabelText(/Expense Title/i), { target: { value: 'Printer Toner' } });
    fireEvent.change(screen.getByLabelText(/^Category/i), { target: { value: 'Supplies' } });
    fireEvent.change(screen.getByLabelText(/Amount/i), { target: { value: '45.00' } });
    fireEvent.click(screen.getByRole('button', { name: /Create Expense/i }));

    await waitFor(() => {
      expect(createSpy).toHaveBeenCalledWith(
        expect.objectContaining({ title: 'Printer Toner', category: 'Supplies', amount: 45 }),
      );
    });

    // Edit active expense
    fireEvent.click(screen.getByRole('button', { name: /Edit Fiber Internet/i }));
    fireEvent.change(screen.getByLabelText(/Amount/i), { target: { value: '130' } });
    fireEvent.click(screen.getByRole('button', { name: /Save Changes/i }));

    await waitFor(() => {
      expect(updateSpy).toHaveBeenCalledWith(
        'exp-1',
        expect.objectContaining({ amount: 130 }),
      );
    });

    // Soft-cancel with mandatory reason
    fireEvent.click(screen.getByRole('button', { name: /Cancel Fiber Internet/i }));
    fireEvent.click(screen.getByRole('button', { name: /Confirm Cancel/i }));
    expect(screen.getByText(/Cancellation reason is required/i)).toBeInTheDocument();

    fireEvent.change(screen.getByLabelText(/Cancellation Reason/i), {
      target: { value: 'Refunded vendor invoice' },
    });
    fireEvent.click(screen.getByRole('button', { name: /Confirm Cancel/i }));

    await waitFor(() => {
      expect(cancelSpy).toHaveBeenCalledWith('exp-1', 'Refunded vendor invoice');
    });

    unmount();

    // STAFF: can create/view, cannot edit or cancel
    vi.spyOn(authService, 'refreshAuthSession').mockResolvedValue(buildAuth('STAFF'));
    renderWithProviders(<ExpensesPage />);

    await waitFor(() => {
      expect(screen.getByText('Staff: Create & View Only')).toBeInTheDocument();
    });
    expect(screen.queryByRole('button', { name: /Edit Fiber Internet/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Cancel Fiber Internet/i })).not.toBeInTheDocument();
  });

  it('renders AI Insights READY forecast, INSUFFICIENT_DATA, UNAVAILABLE fallback, and STAFF RBAC guard', async () => {
    vi.spyOn(authService, 'refreshAuthSession').mockResolvedValue(buildAuth('OWNER'));
    const forecastSpy = vi
      .spyOn(analyticsService, 'fetchAiForecast')
      .mockResolvedValueOnce({
        aiServiceAvailable: true,
        status: 'INSUFFICIENT_DATA',
        serviceNotice: null,
        currencyCode: 'USD',
        forecastPeriod: 'Unavailable',
        dataPeriodUsed: '2026-12-10 to 2026-12-12',
        dataPointsCount: 3,
        methodology: 'OLS + WMA',
        confidenceLevel: 'N/A',
        trendDirection: 'INSUFFICIENT_DATA',
        predictedTotalRevenue: null,
        predictions: [],
        productPredictions: [],
        insufficientDataReason: 'At least 7 daily historical data points are required.',
        limitations: ['Statistical estimates only.'],
      })
      .mockResolvedValueOnce({
        aiServiceAvailable: false,
        status: 'UNAVAILABLE',
        serviceNotice: 'AI forecasting service is temporarily unavailable.',
        currencyCode: 'USD',
        forecastPeriod: 'Unavailable',
        dataPeriodUsed: 'Unavailable',
        dataPointsCount: 0,
        methodology: 'Unavailable',
        confidenceLevel: 'Unavailable',
        trendDirection: 'INSUFFICIENT_DATA',
        predictedTotalRevenue: null,
        predictions: [],
        productPredictions: [],
        insufficientDataReason: 'AI service offline',
        limitations: [],
      })
      .mockResolvedValueOnce({
        aiServiceAvailable: true,
        status: 'READY',
        serviceNotice: null,
        currencyCode: 'USD',
        forecastPeriod: '2026-12-15 to 2026-12-28',
        dataPeriodUsed: '2026-12-01 to 2026-12-14',
        dataPointsCount: 14,
        methodology: 'Blended OLS + WMA',
        confidenceLevel: '90% interval',
        trendDirection: 'UP',
        predictedTotalRevenue: 4200,
        predictions: [
          {
            forecast_date: '2026-12-15',
            predicted_revenue: 300,
            lower_bound: 240,
            upper_bound: 360,
            predicted_orders: 3,
          },
        ],
        productPredictions: [
          {
            product_ref: 'p-1',
            sku: 'SKU-1',
            product_name: 'Espresso Beans',
            current_stock: 4,
            reorder_level: 5,
            avg_daily_demand: 1.5,
            predicted_demand_horizon: 21,
            estimated_days_to_stockout: 2.7,
            low_stock_risk: 'HIGH',
            recommended_reorder_qty: 17,
          },
        ],
        insufficientDataReason: null,
        limitations: ['Forecasts are statistical estimates, not guarantees.'],
      });

    vi.spyOn(analyticsService, 'fetchAiInsights').mockResolvedValue({
      aiServiceAvailable: true,
      status: 'READY',
      serviceNotice: null,
      currencyCode: 'USD',
      dataPeriodUsed: '2026-12-01 to 2026-12-14',
      dataPointsCount: 14,
      salesTrendDirection: 'UP',
      salesTrendPercent: 18.5,
      anomalyDetectionReady: true,
      anomalyInsufficientReason: null,
      anomalies: [],
      lowStockAlerts: [],
      insights: [
        {
          code: 'SALES_MOMENTUM',
          category: 'SALES_TREND',
          severity: 'INFO',
          title: 'Revenue trending up',
          message: 'Daily average increased.',
          supporting_metric: '18.5%',
        },
      ],
      limitations: ['Aggregated anonymized data only.'],
    });

    const { unmount } = renderWithProviders(<AiInsightsPage />);

    // 1. INSUFFICIENT_DATA
    await waitFor(() => {
      expect(screen.getByText(/Insufficient Historical Data for Forecasting/i)).toBeInTheDocument();
    });

    // 2. UNAVAILABLE fallback on refresh
    fireEvent.click(screen.getByRole('button', { name: /Refresh/i }));
    await waitFor(() => {
      expect(screen.getByText(/AI Service Temporarily Unavailable/i)).toBeInTheDocument();
    });

    // 3. READY forecast with confidence interval & SKU demand
    fireEvent.change(screen.getByLabelText(/Forecast horizon/i), { target: { value: '30' } });
    await waitFor(() => {
      expect(forecastSpy).toHaveBeenCalledTimes(3);
      expect(screen.getByText('$4,200.00')).toBeInTheDocument();
      expect(screen.getByText('Espresso Beans')).toBeInTheDocument();
      expect(screen.getByText('2.7d')).toBeInTheDocument();
    });

    unmount();

    // 4. STAFF RBAC guard
    vi.spyOn(authService, 'refreshAuthSession').mockResolvedValue(buildAuth('STAFF'));
    renderWithProviders(<AiInsightsPage />);
    await waitFor(() => {
      expect(screen.getByText(/Owner or Admin Access Required/i)).toBeInTheDocument();
    });
  });

  it('guards formatCurrency, blocks blank inventory adjustments, and hides AI Insights link from STAFF', async () => {
    expect(formatCurrency(null)).toBe('—');
    expect(formatCurrency(undefined)).toBe('—');
    expect(formatCurrency(Number.NaN)).toBe('—');
    expect(formatCurrency(42.5, 'INVALID')).toBe('$42.50');

    const adjustSpy = vi.spyOn(inventoryService, 'recordStockAdjustment');
    const onCompleted = vi.fn();
    renderWithProviders(
      <InventoryOperationModal
        mode="ADJUSTMENT"
        products={[
          {
            id: 'prod-1',
            categoryId: null,
            categoryName: null,
            name: 'Sample Item',
            description: null,
            sku: 'SMP-1',
            barcode: null,
            costPrice: 10,
            sellingPrice: 20,
            taxRatePercent: 0,
            taxInclusive: false,
            stockQuantity: 15,
            lowStockThreshold: 3,
            lowStock: false,
            unit: 'PCS',
            active: true,
            createdAt: '2026-12-10T10:00:00Z',
            updatedAt: '2026-12-10T10:00:00Z',
          },
        ]}
        preselectedProductId="prod-1"
        onClose={vi.fn()}
        onCompleted={onCompleted}
      />,
    );

    fireEvent.change(screen.getByLabelText(/New Exact Stock Quantity/i), { target: { value: '' } });
    fireEvent.change(screen.getByLabelText(/Reason/i), { target: { value: 'Physical count' } });
    fireEvent.click(screen.getByRole('button', { name: /Apply Adjustment/i }));
    await waitFor(() => {
      expect(screen.getByText('Quantity is required.')).toBeInTheDocument();
    });
    expect(adjustSpy).not.toHaveBeenCalled();

    vi.spyOn(authService, 'refreshAuthSession').mockResolvedValue(buildAuth('STAFF'));
    renderWithProviders(<Sidebar mobileOpen={false} onCloseMobile={vi.fn()} />);
    await waitFor(() => {
      expect(screen.getByText('Alice Retail')).toBeInTheDocument();
      expect(screen.getByRole('link', { name: /Reports/i })).toBeInTheDocument();
    });
    expect(screen.queryByRole('link', { name: /AI Insights/i })).not.toBeInTheDocument();
  });

  it('renders STAFF-redacted null inventory cost metrics as restricted', () => {
    render(
      <ToastProvider>
        <InventoryReportPanel
          inventory={{
            currencyCode: 'USD',
            period: PERIOD_META,
            totalActiveProducts: 1,
            totalUnitsOnHand: 4,
            lowStockCount: 1,
            outOfStockCount: 0,
            totalRetailValuation: 120,
            totalCostValuation: null,
            productsWithCostCount: null,
            costValuationCoveragePercent: null,
            stockInUnitsInPeriod: 4,
            stockOutUnitsInPeriod: 0,
            adjustmentEventsInPeriod: 0,
            returnUnitsInPeriod: 0,
            movementDataSufficient: true,
            movementDataNote: null,
            lowStockProducts: [],
            outOfStockProducts: [],
            fastMovingProducts: [],
            slowMovingProducts: [],
            movementTrends: [],
          }}
          dateParams={{ preset: 'THIS_MONTH' }}
        />
      </ToastProvider>,
    );

    expect(screen.getByText('Unavailable / Restricted')).toBeInTheDocument();
    expect(screen.getByText('Cost coverage: Unavailable / Restricted')).toBeInTheDocument();
  });
});
