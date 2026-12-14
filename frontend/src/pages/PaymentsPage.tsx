import { CreditCard } from 'lucide-react';
import { useCallback, useEffect, useState } from 'react';
import { Badge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { Card, CardBody, CardHeader } from '../components/ui/Card';
import { EmptyState } from '../components/ui/EmptyState';
import { PageHeader } from '../components/ui/PageHeader';
import { PaginationBar } from '../components/ui/PaginationBar';
import { useAuth } from '../context/AuthContext';
import { extractErrorMessage, formatCurrency, formatDateTime } from '../lib/formatters';
import {
  listPayments,
  type PaymentDto,
  type PaymentMethod,
} from '../services/billingService';
import type { PageResponse } from '../services/categoryService';

export function PaymentsPage() {
  const { user } = useAuth();
  const activeBusiness = user?.memberships.find(
    (m) => m.businessId === user.activeBusinessId,
  );
  const currencyCode = activeBusiness?.currencyCode ?? 'USD';

  const [methodFilter, setMethodFilter] = useState<PaymentMethod | ''>('');
  const [includeCancelledInvoices, setIncludeCancelledInvoices] = useState(true);
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');
  const [page, setPage] = useState(0);

  const [pageData, setPageData] = useState<PageResponse<PaymentDto> | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);

  const loadPayments = useCallback(async () => {
    setIsLoading(true);
    setLoadError(null);
    try {
      const res = await listPayments({
        method: methodFilter,
        includeCancelledInvoices,
        from: fromDate || undefined,
        to: toDate || undefined,
        page,
        size: 15,
      });
      setPageData(res);
    } catch (err) {
      setLoadError(extractErrorMessage(err, 'Failed to load payments.'));
    } finally {
      setIsLoading(false);
    }
  }, [methodFilter, includeCancelledInvoices, fromDate, toDate, page]);

  useEffect(() => {
    void loadPayments();
  }, [loadPayments]);

  return (
    <div>
      <PageHeader
        title="Payment History"
        subtitle="Audit ledger of collected Cash, UPI, Card, and Bank Transfer invoice payments."
      />

      <Card className="mb-6">
        <CardBody className="flex flex-wrap items-center gap-3">
          <select
            value={methodFilter}
            onChange={(e) => {
              setPage(0);
              setMethodFilter(e.target.value as PaymentMethod | '');
            }}
            aria-label="Filter payments by method"
            className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700"
          >
            <option value="">All payment methods</option>
            <option value="CASH">Cash</option>
            <option value="UPI">UPI</option>
            <option value="CARD">Card</option>
            <option value="BANK_TRANSFER">Bank Transfer</option>
          </select>

          <input
            type="date"
            value={fromDate}
            onChange={(e) => {
              setPage(0);
              setFromDate(e.target.value);
            }}
            aria-label="Filter payments from date"
            className="rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-700"
          />

          <input
            type="date"
            value={toDate}
            onChange={(e) => {
              setPage(0);
              setToDate(e.target.value);
            }}
            aria-label="Filter payments to date"
            className="rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-700"
          />

          <select
            value={includeCancelledInvoices ? 'all' : 'active'}
            onChange={(e) => {
              setPage(0);
              setIncludeCancelledInvoices(e.target.value === 'all');
            }}
            aria-label="Filter payments by invoice cancellation state"
            className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700"
          >
            <option value="all">All payments (incl. cancelled invoices)</option>
            <option value="active">Active invoices only (matches cash analytics)</option>
          </select>
        </CardBody>
      </Card>

      {loadError && (
        <div
          role="alert"
          className="mb-6 flex items-center justify-between rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800"
        >
          <span>{loadError}</span>
          <Button variant="secondary" onClick={() => void loadPayments()}>
            Retry
          </Button>
        </div>
      )}

      {isLoading ? (
        <Card>
          <CardBody className="py-12 text-center text-sm text-slate-500">
            Loading payments...
          </CardBody>
        </Card>
      ) : !pageData || pageData.content.length === 0 ? (
        <EmptyState
          icon={<CreditCard className="h-6 w-6" />}
          title="No payments recorded"
          description="Payments collected during POS checkout or on open invoices will appear here."
        />
      ) : (
        <Card>
          <CardHeader>
            <h3 className="text-sm font-semibold text-slate-900">
              Recorded Payments ({pageData.totalElements})
            </h3>
          </CardHeader>
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
              <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wider text-slate-500">
                <tr>
                  <th className="px-4 py-3">Paid At</th>
                  <th className="px-4 py-3">Invoice #</th>
                  <th className="px-4 py-3">Method</th>
                  <th className="px-4 py-3">Reference</th>
                  <th className="px-4 py-3">Recorded By</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3 text-right">Amount</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200 bg-white">
                {pageData.content.map((payment) => {
                  const isCancelledInvoice =
                    payment.invoiceStatus === 'CANCELLED' ||
                    payment.invoiceStatus === 'VOID' ||
                    payment.countsTowardActiveCollections === false;
                  return (
                    <tr key={payment.id} className="hover:bg-slate-50/70">
                      <td className="px-4 py-3 text-xs text-slate-500">
                        {formatDateTime(payment.paidAt)}
                      </td>
                      <td className="px-4 py-3">
                        <div className="flex flex-wrap items-center gap-1.5">
                          <span className="font-mono font-medium text-slate-900">
                            {payment.invoiceNumber}
                          </span>
                          {payment.invoiceStatus && (
                            <Badge tone={isCancelledInvoice ? 'danger' : 'neutral'}>
                              {payment.invoiceStatus}
                            </Badge>
                          )}
                        </div>
                        {isCancelledInvoice && (
                          <p className="mt-1 text-[11px] text-amber-700">
                            {payment.accountingNote ||
                              'Historical payment on cancelled invoice; excluded from active cash analytics.'}
                          </p>
                        )}
                      </td>
                      <td className="px-4 py-3">
                        <Badge tone="brand">{payment.paymentMethod}</Badge>
                      </td>
                      <td className="px-4 py-3 font-mono text-xs text-slate-600">
                        {payment.referenceCode || '—'}
                      </td>
                      <td className="px-4 py-3 text-xs text-slate-600">
                        {payment.recordedByName || 'User'}
                      </td>
                      <td className="px-4 py-3">
                        <Badge
                          tone={
                            isCancelledInvoice
                              ? 'warning'
                              : payment.status === 'COMPLETED'
                                ? 'success'
                                : 'neutral'
                          }
                        >
                          {payment.status}
                        </Badge>
                      </td>
                      <td
                        className={`px-4 py-3 text-right font-semibold ${
                          isCancelledInvoice ? 'text-slate-500 line-through' : 'text-emerald-700'
                        }`}
                      >
                        {formatCurrency(payment.amount, currencyCode)}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
          <PaginationBar
            page={pageData.page}
            totalPages={pageData.totalPages}
            totalElements={pageData.totalElements}
            size={pageData.size}
            onPageChange={setPage}
          />
        </Card>
      )}
    </div>
  );
}
