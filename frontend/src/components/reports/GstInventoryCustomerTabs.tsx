import type {
  CustomerAnalyticsDto,
  DateRangeParams,
  GstAnalyticsDto,
  InventoryAnalyticsDto,
} from '../../services/analyticsService';
import { formatCurrency, formatDateTime } from '../../lib/formatters';
import { ExportReportButtons } from '../analytics/ExportReportButtons';
import { BarComparisonChart } from '../charts/BarComparisonChart';
import { Badge } from '../ui/Badge';
import { Card, CardBody, CardHeader } from '../ui/Card';
import { PaginationBar } from '../ui/PaginationBar';

export function GstReportPanel({
  gst,
  dateParams,
  onPageChange,
}: {
  gst: GstAnalyticsDto;
  dateParams: DateRangeParams;
  onPageChange: (nextPage: number) => void;
}) {
  const currency = gst.currencyCode;

  return (
    <div className="space-y-6">
      <div className="flex justify-end">
        <ExportReportButtons reportType="gst" dateParams={dateParams} labelPrefix="GST" />
      </div>

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-5">
        <Card>
          <CardBody>
            <p className="text-xs font-medium text-slate-500">Taxable Value</p>
            <p className="mt-1 text-xl font-bold text-slate-900">
              {formatCurrency(gst.totalTaxableAmount, currency)}
            </p>
          </CardBody>
        </Card>
        <Card>
          <CardBody>
            <p className="text-xs font-medium text-slate-500">CGST</p>
            <p className="mt-1 text-xl font-bold text-slate-900">
              {formatCurrency(gst.totalCgstAmount, currency)}
            </p>
          </CardBody>
        </Card>
        <Card>
          <CardBody>
            <p className="text-xs font-medium text-slate-500">SGST</p>
            <p className="mt-1 text-xl font-bold text-slate-900">
              {formatCurrency(gst.totalSgstAmount, currency)}
            </p>
          </CardBody>
        </Card>
        <Card>
          <CardBody>
            <p className="text-xs font-medium text-slate-500">IGST</p>
            <p className="mt-1 text-xl font-bold text-slate-900">
              {formatCurrency(gst.totalIgstAmount, currency)}
            </p>
          </CardBody>
        </Card>
        <Card>
          <CardBody>
            <p className="text-xs font-medium text-slate-500">Total GST Collected</p>
            <p className="mt-1 text-xl font-bold text-brand-700">
              {formatCurrency(gst.totalTaxCollected, currency)}
            </p>
            <p className="mt-0.5 text-xs text-slate-500">{gst.invoiceCount} invoices</p>
          </CardBody>
        </Card>
      </div>

      {gst.rateSlabBreakdown.length > 0 && (
        <Card>
          <CardHeader>
            <h3 className="text-sm font-semibold text-slate-900">GST Rate Slab Summary</h3>
          </CardHeader>
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
              <thead className="bg-slate-50 text-xs font-semibold uppercase text-slate-500">
                <tr>
                  <th className="px-4 py-3">GST Rate</th>
                  <th className="px-4 py-3 text-right">Taxable</th>
                  <th className="px-4 py-3 text-right">CGST</th>
                  <th className="px-4 py-3 text-right">SGST</th>
                  <th className="px-4 py-3 text-right">IGST</th>
                  <th className="px-4 py-3 text-right">Total Tax</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200 bg-white">
                {gst.rateSlabBreakdown.map((slab) => (
                  <tr key={slab.taxRatePercent}>
                    <td className="px-4 py-3 font-medium text-slate-900">{slab.taxRatePercent}%</td>
                    <td className="px-4 py-3 text-right">{formatCurrency(slab.taxableAmount, currency)}</td>
                    <td className="px-4 py-3 text-right">{formatCurrency(slab.cgstAmount, currency)}</td>
                    <td className="px-4 py-3 text-right">{formatCurrency(slab.sgstAmount, currency)}</td>
                    <td className="px-4 py-3 text-right">{formatCurrency(slab.igstAmount, currency)}</td>
                    <td className="px-4 py-3 text-right font-semibold text-slate-900">
                      {formatCurrency(slab.totalTax, currency)}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </Card>
      )}

      <Card>
        <CardHeader>
          <h3 className="text-sm font-semibold text-slate-900">Invoice-Wise GST Register</h3>
        </CardHeader>
        {gst.invoices.content.length === 0 ? (
          <CardBody className="py-10 text-center text-xs text-slate-500">
            No taxable invoices found in the selected period.
          </CardBody>
        ) : (
          <>
            <div className="overflow-x-auto">
              <table className="min-w-full divide-y divide-slate-200 text-left text-xs">
                <thead className="bg-slate-50 font-semibold uppercase text-slate-500">
                  <tr>
                    <th className="px-3 py-3">Invoice #</th>
                    <th className="px-3 py-3">Issued</th>
                    <th className="px-3 py-3">Customer / GSTIN</th>
                    <th className="px-3 py-3">Supply</th>
                    <th className="px-3 py-3 text-right">Taxable</th>
                    <th className="px-3 py-3 text-right">CGST</th>
                    <th className="px-3 py-3 text-right">SGST</th>
                    <th className="px-3 py-3 text-right">IGST</th>
                    <th className="px-3 py-3 text-right">Total</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-200 bg-white">
                  {gst.invoices.content.map((row) => (
                    <tr key={row.invoiceId}>
                      <td className="px-3 py-2.5 font-mono font-semibold text-slate-900">
                        {row.invoiceNumber}
                      </td>
                      <td className="px-3 py-2.5 text-slate-600">{formatDateTime(row.issuedAt)}</td>
                      <td className="px-3 py-2.5">
                        <div className="font-medium text-slate-900">{row.customerName}</div>
                        <div className="font-mono text-[11px] text-slate-500">
                          {row.customerGstin || 'Unregistered'}
                        </div>
                      </td>
                      <td className="px-3 py-2.5">
                        <Badge tone="neutral">{row.supplyType}</Badge>
                      </td>
                      <td className="px-3 py-2.5 text-right">{formatCurrency(row.taxableAmount, currency)}</td>
                      <td className="px-3 py-2.5 text-right">{formatCurrency(row.cgstAmount, currency)}</td>
                      <td className="px-3 py-2.5 text-right">{formatCurrency(row.sgstAmount, currency)}</td>
                      <td className="px-3 py-2.5 text-right">{formatCurrency(row.igstAmount, currency)}</td>
                      <td className="px-3 py-2.5 text-right font-semibold text-slate-900">
                        {formatCurrency(row.totalAmount, currency)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <PaginationBar
              page={gst.invoices.page}
              totalPages={gst.invoices.totalPages}
              totalElements={gst.invoices.totalElements}
              size={gst.invoices.size}
              onPageChange={onPageChange}
            />
          </>
        )}
      </Card>
    </div>
  );
}

export function InventoryReportPanel({
  inventory,
  dateParams,
}: {
  inventory: InventoryAnalyticsDto;
  dateParams: DateRangeParams;
}) {
  const currency = inventory.currencyCode;

  return (
    <div className="space-y-6">
      <div className="flex justify-end">
        <ExportReportButtons reportType="inventory" dateParams={dateParams} labelPrefix="Inventory" />
      </div>

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <Card>
          <CardBody>
            <p className="text-xs font-medium text-slate-500">Retail Stock Valuation</p>
            <p className="mt-1 text-xl font-bold text-slate-900">
              {formatCurrency(inventory.totalRetailValuation, currency)}
            </p>
            <p className="mt-0.5 text-xs text-slate-500">
              {inventory.totalUnitsOnHand} units across {inventory.totalActiveProducts} SKUs
            </p>
          </CardBody>
        </Card>
        <Card>
          <CardBody>
            <p className="text-xs font-medium text-slate-500">Cost Stock Valuation</p>
            <p className="mt-1 text-xl font-bold text-slate-900">
              {inventory.totalCostValuation !== null
                ? formatCurrency(inventory.totalCostValuation, currency)
                : 'Unavailable / Restricted'}
            </p>
            <p className="mt-0.5 text-xs text-slate-500">
              {inventory.costValuationCoveragePercent !== null
                ? `Cost coverage: ${inventory.costValuationCoveragePercent}%`
                : 'Cost coverage: Unavailable / Restricted'}
            </p>
          </CardBody>
        </Card>
        <Card>
          <CardBody>
            <p className="text-xs font-medium text-slate-500">Stock Alerts</p>
            <p className="mt-1 text-xl font-bold text-amber-700">
              {inventory.lowStockCount} Low • {inventory.outOfStockCount} Out
            </p>
          </CardBody>
        </Card>
        <Card>
          <CardBody>
            <p className="text-xs font-medium text-slate-500">Period Movements</p>
            <p className="mt-1 text-sm font-semibold text-slate-900">
              +{inventory.stockInUnitsInPeriod} In / -{inventory.stockOutUnitsInPeriod} Out
            </p>
            <p className="mt-0.5 text-xs text-slate-500">
              {inventory.returnUnitsInPeriod} returned • {inventory.adjustmentEventsInPeriod} adjustments
            </p>
          </CardBody>
        </Card>
      </div>

      <Card>
        <CardHeader>
          <h3 className="text-sm font-semibold text-slate-900">Stock Movement Trend</h3>
        </CardHeader>
        <CardBody>
          <BarComparisonChart
            title="Inventory In vs Out Units"
            labels={inventory.movementTrends.map((t) => t.dateLabel)}
            series={[
              {
                id: 'in',
                label: 'Stock In',
                color: '#10b981',
                values: inventory.movementTrends.map((t) => t.stockInUnits),
              },
              {
                id: 'out',
                label: 'Stock Out',
                color: '#ef4444',
                values: inventory.movementTrends.map((t) => t.stockOutUnits),
              },
            ]}
            valueFormatter={(v) => `${Math.round(v)} units`}
            emptyMessage="No stock movement events recorded in this period."
          />
        </CardBody>
      </Card>

      <div className="grid gap-6 lg:grid-cols-2">
        <Card>
          <CardHeader>
            <h3 className="text-sm font-semibold text-slate-900">Fast-Moving Products</h3>
          </CardHeader>
          <CardBody>
            {!inventory.movementDataSufficient ? (
              <p className="text-xs text-slate-500">
                {inventory.movementDataNote || 'Insufficient outbound movement history in this period.'}
              </p>
            ) : (
              <ul className="divide-y divide-slate-100 text-sm">
                {inventory.fastMovingProducts.map((p) => (
                  <li key={p.productId} className="flex items-center justify-between py-2">
                    <div>
                      <p className="font-medium text-slate-900">{p.name}</p>
                      <p className="text-xs text-slate-500">
                        {p.sku} • On hand: {p.currentStock}
                      </p>
                    </div>
                    <Badge tone="success">{p.unitsOutInPeriod} sold</Badge>
                  </li>
                ))}
              </ul>
            )}
          </CardBody>
        </Card>

        <Card>
          <CardHeader>
            <h3 className="text-sm font-semibold text-slate-900">Low & Out-of-Stock Alerts</h3>
          </CardHeader>
          <CardBody>
            {inventory.outOfStockProducts.length === 0 && inventory.lowStockProducts.length === 0 ? (
              <p className="text-xs text-slate-500">All active products are above reorder thresholds.</p>
            ) : (
              <ul className="divide-y divide-slate-100 text-sm">
                {[...inventory.outOfStockProducts, ...inventory.lowStockProducts].map((p) => (
                  <li key={p.productId} className="flex items-center justify-between py-2">
                    <div>
                      <p className="font-medium text-slate-900">{p.name}</p>
                      <p className="text-xs text-slate-500">
                        {p.sku} • Threshold: {p.reorderLevel}
                      </p>
                    </div>
                    <Badge tone={p.stockQuantity === 0 ? 'danger' : 'warning'}>
                      {p.stockQuantity} {p.unit}
                    </Badge>
                  </li>
                ))}
              </ul>
            )}
          </CardBody>
        </Card>
      </div>
    </div>
  );
}

export function CustomerReportPanel({
  customers,
  dateParams,
  onPageChange,
}: {
  customers: CustomerAnalyticsDto;
  dateParams: DateRangeParams;
  onPageChange: (nextPage: number) => void;
}) {
  const currency = customers.currencyCode;

  return (
    <div className="space-y-6">
      <div className="flex justify-end">
        <ExportReportButtons reportType="customers" dateParams={dateParams} labelPrefix="Customer" />
      </div>

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <Card>
          <CardBody>
            <p className="text-xs font-medium text-slate-500">Active Customers</p>
            <p className="mt-1 text-xl font-bold text-slate-900">{customers.totalActiveCustomers}</p>
            <p className="mt-0.5 text-xs text-slate-500">
              {customers.customersWithOrdersInPeriod} ordered in period
            </p>
          </CardBody>
        </Card>
        <Card>
          <CardBody>
            <p className="text-xs font-medium text-slate-500">Repeat vs One-Time</p>
            <p className="mt-1 text-xl font-bold text-slate-900">
              {customers.repeatCustomersCount} Repeat • {customers.oneTimeCustomersCount} One-Time
            </p>
            <p className="mt-0.5 text-xs text-slate-500">
              New: {customers.newCustomersInPeriod} • Returning: {customers.returningCustomersInPeriod}
            </p>
          </CardBody>
        </Card>
        <Card>
          <CardBody>
            <p className="text-xs font-medium text-slate-500">Identified Customer Spend</p>
            <p className="mt-1 text-xl font-bold text-slate-900">
              {formatCurrency(customers.totalIdentifiedCustomerSpend, currency)}
            </p>
            <p className="mt-0.5 text-xs text-slate-500">
              Walk-in spend: {formatCurrency(customers.walkInSpend, currency)}
            </p>
          </CardBody>
        </Card>
        <Card>
          <CardBody>
            <p className="text-xs font-medium text-slate-500">Customer AOV</p>
            <p className="mt-1 text-xl font-bold text-slate-900">
              {formatCurrency(customers.averageCustomerOrderValue, currency)}
            </p>
          </CardBody>
        </Card>
      </div>

      <Card>
        <CardHeader>
          <h3 className="text-sm font-semibold text-slate-900">Top Customers</h3>
        </CardHeader>
        {customers.topCustomers.content.length === 0 ? (
          <CardBody className="py-10 text-center text-xs text-slate-500">
            No customer-linked orders found in this period.
          </CardBody>
        ) : (
          <>
            <div className="overflow-x-auto">
              <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
                <thead className="bg-slate-50 text-xs font-semibold uppercase text-slate-500">
                  <tr>
                    <th className="px-4 py-3">Customer</th>
                    <th className="px-4 py-3 text-right">Orders</th>
                    <th className="px-4 py-3 text-right">Lifetime</th>
                    <th className="px-4 py-3 text-right">Total Spend</th>
                    <th className="px-4 py-3 text-right">Avg Order</th>
                    <th className="px-4 py-3 text-right">Outstanding</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-200 bg-white">
                  {customers.topCustomers.content.map((c) => (
                    <tr key={c.customerId}>
                      <td className="px-4 py-3">
                        <div className="flex items-center gap-2 font-medium text-slate-900">
                          <span>{c.customerName}</span>
                          {c.repeatCustomer && <Badge tone="brand">Repeat</Badge>}
                        </div>
                        <div className="text-xs text-slate-500">
                          {c.customerCode ?? '—'} {c.phone ? `• ${c.phone}` : ''}
                        </div>
                      </td>
                      <td className="px-4 py-3 text-right">{c.orderCountInPeriod}</td>
                      <td className="px-4 py-3 text-right text-slate-600">{c.lifetimeOrderCount}</td>
                      <td className="px-4 py-3 text-right font-semibold text-slate-900">
                        {formatCurrency(c.totalSpendInPeriod, currency)}
                      </td>
                      <td className="px-4 py-3 text-right">{formatCurrency(c.averageOrderValue, currency)}</td>
                      <td className="px-4 py-3 text-right text-amber-700">
                        {formatCurrency(c.outstandingBalance, currency)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <PaginationBar
              page={customers.topCustomers.page}
              totalPages={customers.topCustomers.totalPages}
              totalElements={customers.topCustomers.totalElements}
              size={customers.topCustomers.size}
              onPageChange={onPageChange}
            />
          </>
        )}
      </Card>
    </div>
  );
}
