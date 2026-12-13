import { Download, Eye, FileText, Search } from 'lucide-react';
import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { InvoiceDetailModal } from '../components/invoices/InvoiceDetailModal';
import { Badge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { Card, CardBody, CardHeader } from '../components/ui/Card';
import { EmptyState } from '../components/ui/EmptyState';
import { PageHeader } from '../components/ui/PageHeader';
import { PaginationBar } from '../components/ui/PaginationBar';
import { useToast } from '../context/ToastContext';
import { extractErrorMessage, formatCurrency, formatDateTime } from '../lib/formatters';
import {
  downloadInvoicePdf,
  getInvoice,
  listInvoices,
  type InvoiceDto,
  type InvoiceStatus,
} from '../services/billingService';
import type { PageResponse } from '../services/categoryService';

const STATUS_BADGE: Record<
  InvoiceStatus,
  'success' | 'warning' | 'danger' | 'brand' | 'neutral'
> = {
  PAID: 'success',
  PARTIALLY_PAID: 'warning',
  ISSUED: 'brand',
  DRAFT: 'neutral',
  CANCELLED: 'danger',
  VOID: 'danger',
};

export function InvoicesPage() {
  const { showToast } = useToast();

  const [searchInput, setSearchInput] = useState('');
  const [appliedSearch, setAppliedSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState<InvoiceStatus | ''>('');
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');
  const [page, setPage] = useState(0);

  const [pageData, setPageData] = useState<PageResponse<InvoiceDto> | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [selectedInvoice, setSelectedInvoice] = useState<InvoiceDto | null>(null);

  const loadInvoices = useCallback(async () => {
    setIsLoading(true);
    setLoadError(null);
    try {
      const res = await listInvoices({
        search: appliedSearch || undefined,
        status: statusFilter,
        from: fromDate || undefined,
        to: toDate || undefined,
        page,
        size: 10,
      });
      setPageData(res);
    } catch (err) {
      setLoadError(extractErrorMessage(err, 'Failed to load invoices.'));
    } finally {
      setIsLoading(false);
    }
  }, [appliedSearch, statusFilter, fromDate, toDate, page]);

  useEffect(() => {
    void loadInvoices();
  }, [loadInvoices]);

  const handleSearchSubmit = (event: FormEvent) => {
    event.preventDefault();
    setPage(0);
    setAppliedSearch(searchInput.trim());
  };

  const handleOpenDetails = async (invoiceSummary: InvoiceDto) => {
    try {
      const full = await getInvoice(invoiceSummary.id);
      setSelectedInvoice(full);
    } catch (err) {
      showToast({
        tone: 'error',
        title: 'Could not open invoice',
        description: extractErrorMessage(err, 'Failed to fetch invoice details.'),
      });
    }
  };

  const handlePdfDownload = async (invoice: InvoiceDto) => {
    try {
      await downloadInvoicePdf(invoice.id, invoice.invoiceNumber);
      showToast({
        tone: 'success',
        title: 'PDF downloaded',
        description: `${invoice.invoiceNumber}.pdf ready.`,
      });
    } catch (err) {
      showToast({
        tone: 'error',
        title: 'PDF export failed',
        description: extractErrorMessage(err, 'Could not download PDF.'),
      });
    }
  };

  return (
    <div>
      <PageHeader
        title="Bills & Invoices"
        subtitle="Inspect immutable invoice snapshots, tax breakdowns, payments, and printable PDFs."
      />

      <Card className="mb-6">
        <CardBody>
          <form onSubmit={handleSearchSubmit} className="grid gap-3 lg:grid-cols-12">
            <div className="relative lg:col-span-5">
              <Search
                className="pointer-events-none absolute top-2.5 left-3 h-4 w-4 text-slate-400"
                aria-hidden="true"
              />
              <input
                type="search"
                value={searchInput}
                onChange={(e) => setSearchInput(e.target.value)}
                placeholder="Search by invoice #, customer name, or phone..."
                aria-label="Search invoices"
                className="w-full rounded-lg border border-slate-300 py-2 pr-3 pl-9 text-sm text-slate-900 focus:border-brand-500 focus:outline-none"
              />
            </div>

            <div className="lg:col-span-2">
              <select
                value={statusFilter}
                onChange={(e) => {
                  setPage(0);
                  setStatusFilter(e.target.value as InvoiceStatus | '');
                }}
                aria-label="Filter invoices by status"
                className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700 focus:border-brand-500 focus:outline-none"
              >
                <option value="">All statuses</option>
                <option value="DRAFT">Draft</option>
                <option value="ISSUED">Issued</option>
                <option value="PARTIALLY_PAID">Partially Paid</option>
                <option value="PAID">Paid</option>
                <option value="CANCELLED">Cancelled</option>
              </select>
            </div>

            <div className="lg:col-span-2">
              <input
                type="date"
                value={fromDate}
                onChange={(e) => {
                  setPage(0);
                  setFromDate(e.target.value);
                }}
                aria-label="Filter invoices from date"
                className="w-full rounded-lg border border-slate-300 px-2.5 py-2 text-sm text-slate-700"
              />
            </div>

            <div className="lg:col-span-2">
              <input
                type="date"
                value={toDate}
                onChange={(e) => {
                  setPage(0);
                  setToDate(e.target.value);
                }}
                aria-label="Filter invoices to date"
                className="w-full rounded-lg border border-slate-300 px-2.5 py-2 text-sm text-slate-700"
              />
            </div>

            <div className="flex justify-end lg:col-span-1">
              <Button type="submit" variant="secondary">
                Apply
              </Button>
            </div>
          </form>
        </CardBody>
      </Card>

      {loadError && (
        <div
          role="alert"
          className="mb-6 flex items-center justify-between rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800"
        >
          <span>{loadError}</span>
          <Button variant="secondary" onClick={() => void loadInvoices()}>
            Retry
          </Button>
        </div>
      )}

      {isLoading ? (
        <Card>
          <CardBody className="py-12 text-center text-sm text-slate-500">
            Loading invoices...
          </CardBody>
        </Card>
      ) : !pageData || pageData.content.length === 0 ? (
        <EmptyState
          icon={<FileText className="h-6 w-6" />}
          title="No invoices found"
          description={
            appliedSearch || statusFilter || fromDate || toDate
              ? 'No invoices match your active filters.'
              : 'Complete a POS sale to generate your first sequential GST invoice.'
          }
        />
      ) : (
        <Card>
          <CardHeader className="flex items-center justify-between">
            <h3 className="text-sm font-semibold text-slate-900">
              Invoices ({pageData.totalElements})
            </h3>
          </CardHeader>
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
              <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wider text-slate-500">
                <tr>
                  <th className="px-4 py-3">Invoice #</th>
                  <th className="px-4 py-3">Customer</th>
                  <th className="px-4 py-3">Issued</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3 text-right">Total</th>
                  <th className="px-4 py-3 text-right">Balance</th>
                  <th className="px-4 py-3 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200 bg-white">
                {pageData.content.map((inv) => (
                  <tr key={inv.id} className="hover:bg-slate-50/70">
                    <td className="px-4 py-3 font-mono font-semibold text-slate-900">
                      {inv.invoiceNumber}
                    </td>
                    <td className="px-4 py-3 text-slate-700">
                      <div>{inv.customerName || 'Walk-in Customer'}</div>
                      <div className="text-xs text-slate-500">{inv.supplyType}</div>
                    </td>
                    <td className="px-4 py-3 text-xs text-slate-500">
                      {formatDateTime(inv.issuedAt)}
                    </td>
                    <td className="px-4 py-3">
                      <Badge tone={STATUS_BADGE[inv.status]}>{inv.status}</Badge>
                    </td>
                    <td className="px-4 py-3 text-right font-semibold text-slate-900">
                      {formatCurrency(inv.totalAmount, inv.currencyCode)}
                    </td>
                    <td className="px-4 py-3 text-right text-xs font-medium text-slate-700">
                      {formatCurrency(inv.balanceDue, inv.currencyCode)}
                    </td>
                    <td className="px-4 py-3 text-right">
                      <div className="inline-flex items-center gap-1">
                        <Button
                          variant="ghost"
                          onClick={() => void handleOpenDetails(inv)}
                          aria-label={`View ${inv.invoiceNumber}`}
                        >
                          <Eye className="h-3.5 w-3.5" aria-hidden="true" />
                          View
                        </Button>
                        <Button
                          variant="ghost"
                          onClick={() => void handlePdfDownload(inv)}
                          aria-label={`Download PDF ${inv.invoiceNumber}`}
                        >
                          <Download className="h-3.5 w-3.5" aria-hidden="true" />
                          PDF
                        </Button>
                      </div>
                    </td>
                  </tr>
                ))}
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

      <InvoiceDetailModal
        invoice={selectedInvoice}
        onClose={() => setSelectedInvoice(null)}
        onUpdated={async (updated) => {
          setSelectedInvoice(updated);
          await loadInvoices();
        }}
      />
    </div>
  );
}
