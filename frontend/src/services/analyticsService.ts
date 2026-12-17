import { apiClient } from '../lib/apiClient';
import type { PageResponse } from './categoryService';

export type DateRangePreset = 'TODAY' | 'THIS_WEEK' | 'THIS_MONTH' | 'THIS_YEAR' | 'CUSTOM';

export interface DateRangeParams {
  preset?: DateRangePreset;
  from?: string;
  to?: string;
  tz?: string;
}

export interface DateRangeMetadata {
  preset: string;
  timezone: string;
  fromDate: string;
  toDate: string;
  previousFromDate: string;
  previousToDate: string;
}

export interface AnalyticsOverviewDto {
  currencyCode: string;
  period: DateRangeMetadata;
  totalRevenue: number;
  totalSales: number;
  taxCollected: number;
  totalExpenses: number;
  cogs: number | null;
  grossProfit: number | null;
  netProfit: number | null;
  profitAvailable: boolean;
  costCoveragePercent: number;
  profitUnavailableReason: string | null;
  averageOrderValue: number;
  totalInvoices: number;
  cancelledInvoices: number;
  paidAmount: number;
  pendingAmount: number;
  cashCollectedInPeriod: number;
  previousTotalSales: number;
  salesGrowthPercent: number | null;
  paymentStatusDistribution: Array<{
    status: string;
    invoiceCount: number;
    amount: number;
  }>;
}

export interface SalesBucketDto {
  periodLabel: string;
  invoiceCount: number;
  netRevenue: number;
  grossSales: number;
  taxAmount: number;
}

export interface SalesAnalyticsDto {
  currencyCode: string;
  period: DateRangeMetadata;
  totalSales: number;
  netRevenue: number;
  taxAmount: number;
  discountAmount: number;
  averageOrderValue: number;
  totalInvoices: number;
  paidInvoices: number;
  partiallyPaidInvoices: number;
  unpaidIssuedInvoices: number;
  cancelledInvoices: number;
  cancelledSalesAmount: number;
  previousTotalSales: number;
  salesGrowthPercent: number | null;
  categoryPerformance: Array<{
    categoryName: string;
    unitsSold: number;
    netRevenue: number;
    grossSales: number;
  }>;
  dailySales: SalesBucketDto[];
  weeklySales: SalesBucketDto[];
  monthlySales: SalesBucketDto[];
}

export interface RevenueTrendsDto {
  currencyCode: string;
  period: DateRangeMetadata;
  granularity: string;
  points: Array<{
    label: string;
    netRevenue: number;
    grossSales: number;
    expenses: number;
    grossProfit: number | null;
    netProfit: number | null;
    profitAvailable: boolean;
    invoiceCount: number;
  }>;
}

export interface ProductPerformanceDto {
  productId: string;
  productName: string;
  sku: string | null;
  categoryName: string;
  unitsSold: number;
  netRevenue: number;
  taxAmount: number;
  grossSales: number;
  cogs: number | null;
  grossProfit: number | null;
  profitAvailable: boolean;
}

export interface TopProductsAnalyticsDto {
  currencyCode: string;
  period: DateRangeMetadata;
  products: PageResponse<ProductPerformanceDto>;
}

export interface ProfitAnalyticsDto {
  currencyCode: string;
  period: DateRangeMetadata;
  netRevenue: number;
  grossSales: number;
  cogs: number | null;
  grossProfit: number | null;
  totalExpenses: number;
  netProfit: number | null;
  grossMarginPercent: number | null;
  netMarginPercent: number | null;
  profitAvailable: boolean;
  totalSoldItemsCount: number;
  itemsWithCostCount: number;
  costCoveragePercent: number;
  profitUnavailableReason: string | null;
  methodologyNotes: string[];
  monthlyComparison: Array<{
    monthLabel: string;
    netRevenue: number;
    cogs: number | null;
    expenses: number;
    grossProfit: number | null;
    netProfit: number | null;
    profitAvailable: boolean;
  }>;
}

export interface ExpenseAnalyticsDto {
  currencyCode: string;
  period: DateRangeMetadata;
  totalActiveExpenses: number;
  activeExpenseCount: number;
  cancelledExpenseCount: number;
  cancelledExpensesAmount: number;
  previousActiveExpenses: number;
  expenseGrowthPercent: number | null;
  categoryBreakdown: Array<{
    category: string;
    expenseCount: number;
    totalAmount: number;
    sharePercent: number;
  }>;
  monthlyTrends: Array<{
    monthLabel: string;
    activeExpenses: number;
    netRevenue: number;
  }>;
}

export interface GstAnalyticsDto {
  currencyCode: string;
  period: DateRangeMetadata;
  invoiceCount: number;
  totalTaxableAmount: number;
  totalCgstAmount: number;
  totalSgstAmount: number;
  totalIgstAmount: number;
  totalTaxCollected: number;
  totalInvoiceAmount: number;
  rateSlabBreakdown: Array<{
    taxRatePercent: number;
    taxableAmount: number;
    cgstAmount: number;
    sgstAmount: number;
    igstAmount: number;
    totalTax: number;
  }>;
  invoices: PageResponse<{
    invoiceId: string;
    invoiceNumber: string;
    issuedAt: string;
    customerName: string;
    customerGstin: string | null;
    supplyType: string;
    status: string;
    taxableAmount: number;
    cgstAmount: number;
    sgstAmount: number;
    igstAmount: number;
    taxAmount: number;
    totalAmount: number;
  }>;
}

export interface InventoryAnalyticsDto {
  currencyCode: string;
  period: DateRangeMetadata;
  totalActiveProducts: number;
  totalUnitsOnHand: number;
  lowStockCount: number;
  outOfStockCount: number;
  totalRetailValuation: number;
  totalCostValuation: number | null;
  productsWithCostCount: number | null;
  costValuationCoveragePercent: number | null;
  stockInUnitsInPeriod: number;
  stockOutUnitsInPeriod: number;
  adjustmentEventsInPeriod: number;
  returnUnitsInPeriod: number;
  movementDataSufficient: boolean;
  movementDataNote: string | null;
  lowStockProducts: Array<{
    productId: string;
    name: string;
    sku: string;
    categoryName: string;
    stockQuantity: number;
    reorderLevel: number;
    unit: string;
    sellingPrice: number;
    costPrice: number | null;
  }>;
  outOfStockProducts: Array<{
    productId: string;
    name: string;
    sku: string;
    categoryName: string;
    stockQuantity: number;
    reorderLevel: number;
    unit: string;
    sellingPrice: number;
    costPrice: number | null;
  }>;
  fastMovingProducts: Array<{
    productId: string;
    name: string;
    sku: string;
    categoryName: string;
    unitsOutInPeriod: number;
    currentStock: number;
    retailValueOnHand: number;
  }>;
  slowMovingProducts: Array<{
    productId: string;
    name: string;
    sku: string;
    categoryName: string;
    unitsOutInPeriod: number;
    currentStock: number;
    retailValueOnHand: number;
  }>;
  movementTrends: Array<{
    dateLabel: string;
    stockInUnits: number;
    stockOutUnits: number;
    returnUnits: number;
    adjustmentEvents: number;
  }>;
}

export interface CustomerAnalyticsDto {
  currencyCode: string;
  period: DateRangeMetadata;
  totalActiveCustomers: number;
  customersWithOrdersInPeriod: number;
  repeatCustomersCount: number;
  oneTimeCustomersCount: number;
  newCustomersInPeriod: number;
  returningCustomersInPeriod: number;
  totalIdentifiedCustomerSpend: number;
  walkInSpend: number;
  averageCustomerOrderValue: number;
  topCustomers: PageResponse<{
    customerId: string;
    customerCode: string | null;
    customerName: string;
    phone: string | null;
    gstin: string | null;
    orderCountInPeriod: number;
    lifetimeOrderCount: number;
    totalSpendInPeriod: number;
    averageOrderValue: number;
    outstandingBalance: number;
    lastOrderAt: string | null;
    repeatCustomer: boolean;
  }>;
}

export interface ProductDemandPredictionDto {
  product_ref: string;
  sku: string;
  product_name: string;
  current_stock: number;
  reorder_level: number;
  avg_daily_demand: number | null;
  predicted_demand_horizon: number | null;
  estimated_days_to_stockout: number | null;
  low_stock_risk: 'LOW' | 'MEDIUM' | 'HIGH' | 'OUT_OF_STOCK' | 'INSUFFICIENT_DATA';
  recommended_reorder_qty: number;
}

export interface AiForecastDto {
  aiServiceAvailable: boolean;
  status: 'READY' | 'INSUFFICIENT_DATA' | 'UNAVAILABLE';
  serviceNotice: string | null;
  currencyCode: string;
  forecastPeriod: string;
  dataPeriodUsed: string;
  dataPointsCount: number;
  methodology: string;
  confidenceLevel: string;
  trendDirection: 'UP' | 'DOWN' | 'FLAT' | 'INSUFFICIENT_DATA';
  predictedTotalRevenue: number | null;
  predictions: Array<{
    forecast_date: string;
    predicted_revenue: number;
    lower_bound: number;
    upper_bound: number;
    predicted_orders: number;
  }>;
  productPredictions: ProductDemandPredictionDto[];
  insufficientDataReason: string | null;
  limitations: string[];
}

export interface AiInsightsDto {
  aiServiceAvailable: boolean;
  status: 'READY' | 'INSUFFICIENT_DATA' | 'UNAVAILABLE';
  serviceNotice: string | null;
  currencyCode: string;
  dataPeriodUsed: string;
  dataPointsCount: number;
  salesTrendDirection: 'UP' | 'DOWN' | 'FLAT' | 'INSUFFICIENT_DATA';
  salesTrendPercent: number | null;
  anomalyDetectionReady: boolean;
  anomalyInsufficientReason: string | null;
  anomalies: Array<{
    anomaly_date: string;
    metric: 'REVENUE' | 'EXPENSE';
    observed_value: number;
    expected_baseline: number;
    z_score: number;
    severity: 'MEDIUM' | 'HIGH';
    direction: 'SPIKE' | 'DROP';
    summary: string;
  }>;
  lowStockAlerts: ProductDemandPredictionDto[];
  insights: Array<{
    code: string;
    category: string;
    severity: 'INFO' | 'WARNING' | 'CRITICAL';
    title: string;
    message: string;
    supporting_metric: string | null;
  }>;
  limitations: string[];
}

export type ExportReportType = 'sales' | 'profit' | 'gst' | 'inventory' | 'expenses' | 'customers';
export type ExportFormat = 'pdf' | 'xlsx';

function cleanQuery(params: Record<string, unknown>): Record<string, unknown> {
  return Object.fromEntries(
    Object.entries(params).filter(([, v]) => v !== '' && v !== undefined && v !== null),
  );
}

export function getBrowserTimezone(): string {
  try {
    return Intl.DateTimeFormat().resolvedOptions().timeZone || 'UTC';
  } catch {
    return 'UTC';
  }
}

export async function fetchAnalyticsOverview(
  params: DateRangeParams = {},
): Promise<AnalyticsOverviewDto> {
  const { data } = await apiClient.get<AnalyticsOverviewDto>('/analytics/overview', {
    params: cleanQuery({ tz: getBrowserTimezone(), ...params }),
  });
  return data;
}

export async function fetchSalesAnalytics(
  params: DateRangeParams = {},
): Promise<SalesAnalyticsDto> {
  const { data } = await apiClient.get<SalesAnalyticsDto>('/analytics/sales', {
    params: cleanQuery({ tz: getBrowserTimezone(), ...params }),
  });
  return data;
}

export async function fetchRevenueTrends(
  params: DateRangeParams & { granularity?: 'DAILY' | 'MONTHLY' } = {},
): Promise<RevenueTrendsDto> {
  const { data } = await apiClient.get<RevenueTrendsDto>('/analytics/revenue-trends', {
    params: cleanQuery({ tz: getBrowserTimezone(), ...params }),
  });
  return data;
}

export async function fetchTopProducts(
  params: DateRangeParams & { page?: number; size?: number } = {},
): Promise<TopProductsAnalyticsDto> {
  const { data } = await apiClient.get<TopProductsAnalyticsDto>('/analytics/top-products', {
    params: cleanQuery({ tz: getBrowserTimezone(), ...params }),
  });
  return data;
}

export async function fetchProfitAnalytics(
  params: DateRangeParams = {},
): Promise<ProfitAnalyticsDto> {
  const { data } = await apiClient.get<ProfitAnalyticsDto>('/analytics/profit', {
    params: cleanQuery({ tz: getBrowserTimezone(), ...params }),
  });
  return data;
}

export async function fetchExpenseAnalytics(
  params: DateRangeParams = {},
): Promise<ExpenseAnalyticsDto> {
  const { data } = await apiClient.get<ExpenseAnalyticsDto>('/analytics/expenses', {
    params: cleanQuery({ tz: getBrowserTimezone(), ...params }),
  });
  return data;
}

export async function fetchGstAnalytics(
  params: DateRangeParams & { page?: number; size?: number } = {},
): Promise<GstAnalyticsDto> {
  const { data } = await apiClient.get<GstAnalyticsDto>('/analytics/gst', {
    params: cleanQuery({ tz: getBrowserTimezone(), ...params }),
  });
  return data;
}

export async function fetchInventoryAnalytics(
  params: DateRangeParams = {},
): Promise<InventoryAnalyticsDto> {
  const { data } = await apiClient.get<InventoryAnalyticsDto>('/analytics/inventory', {
    params: cleanQuery({ tz: getBrowserTimezone(), ...params }),
  });
  return data;
}

export async function fetchCustomerAnalytics(
  params: DateRangeParams & { page?: number; size?: number } = {},
): Promise<CustomerAnalyticsDto> {
  const { data } = await apiClient.get<CustomerAnalyticsDto>('/analytics/customers', {
    params: cleanQuery({ tz: getBrowserTimezone(), ...params }),
  });
  return data;
}

export async function fetchAiForecast(
  params: { horizonDays?: number; lookbackDays?: number; tz?: string } = {},
): Promise<AiForecastDto> {
  const { data } = await apiClient.get<AiForecastDto>('/analytics/ai/forecast', {
    params: cleanQuery({ tz: getBrowserTimezone(), ...params }),
  });
  return data;
}

export async function fetchAiInsights(
  params: { lookbackDays?: number; tz?: string } = {},
): Promise<AiInsightsDto> {
  const { data } = await apiClient.get<AiInsightsDto>('/analytics/ai/insights', {
    params: cleanQuery({ tz: getBrowserTimezone(), ...params }),
  });
  return data;
}

export async function downloadAnalyticsExport(
  reportType: ExportReportType,
  format: ExportFormat,
  params: DateRangeParams = {},
): Promise<void> {
  const response = await apiClient.get<Blob>(`/analytics/exports/${reportType}`, {
    params: cleanQuery({ tz: getBrowserTimezone(), format, ...params }),
    responseType: 'blob',
  });
  const mimeType =
    format === 'pdf'
      ? 'application/pdf'
      : 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet';
  const blobUrl = window.URL.createObjectURL(new Blob([response.data], { type: mimeType }));
  const anchor = document.createElement('a');
  anchor.href = blobUrl;
  anchor.download = `smartbiz-${reportType}-report.${format}`;
  document.body.appendChild(anchor);
  anchor.click();
  anchor.remove();
  window.setTimeout(() => window.URL.revokeObjectURL(blobUrl), 1000);
}
