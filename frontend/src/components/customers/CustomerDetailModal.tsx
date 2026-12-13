import { X } from 'lucide-react';
import { useEffect, useState } from 'react';
import { Badge } from '../ui/Badge';
import { Button } from '../ui/Button';
import { extractErrorMessage, formatCurrency, formatDateTime } from '../../lib/formatters';
import type { InvoiceDto } from '../../services/billingService';
import { getCustomerInvoices, type CustomerDto } from '../../services/customerService';

interface CustomerDetailModalProps {
  customer: CustomerDto | null;
  currencyCode: string;
  onClose: () => void;
}

export function CustomerDetailModal({
  customer,
  currencyCode,
  onClose,
}: CustomerDetailModalProps) {
  const [invoices, setInvoices] = useState<InvoiceDto[]>([]);
  const [isLoading, setIsLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!customer) {
      return;
    }
    setIsLoading(true);
    setError(null);
    void getCustomerInvoices(customer.id, 0, 10)
      .then((res) => setInvoices(res.content))
      .catch((err) => setError(extractErrorMessage(err, 'Failed to load purchase history.')))
      .finally(() => setIsLoading(false));
  }, [customer]);

  if (!customer) {
    return null;
  }

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center overflow-y-auto bg-slate-900/50 p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="customer-detail-title"
    >
      <div className="my-8 w-full max-w-2xl rounded-xl border border-slate-200 bg-white p-6 shadow-xl">
        <div className="flex items-start justify-between border-b border-slate-100 pb-3">
          <div>
            <h2 id="customer-detail-title" className="text-lg font-semibold text-slate-900">
              {customer.name}
            </h2>
            <p className="mt-0.5 text-xs text-slate-500">
              Code: {customer.customerCode || '—'}
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="rounded-md p-1 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
            aria-label="Close customer details"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <div className="mt-4 flex flex-wrap gap-2">
          <Badge tone={customer.active ? 'success' : 'neutral'}>
            {customer.active ? 'Active' : 'Inactive'}
          </Badge>
          {customer.stateCode && <Badge tone="brand">State: {customer.stateCode}</Badge>}
        </div>

        <dl className="mt-4 grid gap-4 text-sm sm:grid-cols-2">
          <div>
            <dt className="text-xs font-medium text-slate-500">Phone</dt>
            <dd className="mt-0.5 text-slate-900">{customer.phone || '—'}</dd>
          </div>
          <div>
            <dt className="text-xs font-medium text-slate-500">Email</dt>
            <dd className="mt-0.5 text-slate-900">{customer.email || '—'}</dd>
          </div>
          <div>
            <dt className="text-xs font-medium text-slate-500">GSTIN</dt>
            <dd className="mt-0.5 font-mono text-xs text-slate-900">{customer.gstin || '—'}</dd>
          </div>
          <div>
            <dt className="text-xs font-medium text-slate-500">Billing Address</dt>
            <dd className="mt-0.5 text-slate-700">{customer.address || '—'}</dd>
          </div>
        </dl>

        <div className="mt-6 border-t border-slate-100 pt-4">
          <h3 className="text-sm font-semibold text-slate-900">Recent Purchase History</h3>
          {isLoading ? (
            <p className="mt-3 text-xs text-slate-500">Loading purchase history...</p>
          ) : error ? (
            <p className="mt-3 text-xs text-rose-600">{error}</p>
          ) : invoices.length === 0 ? (
            <p className="mt-3 text-xs text-slate-500">No invoices recorded for this customer yet.</p>
          ) : (
            <div className="mt-3 overflow-x-auto rounded-lg border border-slate-200">
              <table className="min-w-full divide-y divide-slate-200 text-left text-xs">
                <thead className="bg-slate-50 font-semibold uppercase text-slate-500">
                  <tr>
                    <th className="px-3 py-2">Invoice</th>
                    <th className="px-3 py-2">Date</th>
                    <th className="px-3 py-2">Status</th>
                    <th className="px-3 py-2 text-right">Total</th>
                    <th className="px-3 py-2 text-right">Balance</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-200 bg-white">
                  {invoices.map((inv) => (
                    <tr key={inv.id}>
                      <td className="px-3 py-2 font-mono font-medium text-slate-900">
                        {inv.invoiceNumber}
                      </td>
                      <td className="px-3 py-2 text-slate-600">{formatDateTime(inv.issuedAt)}</td>
                      <td className="px-3 py-2">
                        <Badge
                          tone={
                            inv.status === 'PAID'
                              ? 'success'
                              : inv.status === 'CANCELLED'
                                ? 'danger'
                                : 'warning'
                          }
                        >
                          {inv.status}
                        </Badge>
                      </td>
                      <td className="px-3 py-2 text-right font-medium text-slate-900">
                        {formatCurrency(inv.totalAmount, inv.currencyCode || currencyCode)}
                      </td>
                      <td className="px-3 py-2 text-right text-slate-700">
                        {formatCurrency(inv.balanceDue, inv.currencyCode || currencyCode)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>

        <div className="mt-6 flex justify-end border-t border-slate-100 pt-4">
          <Button variant="secondary" onClick={onClose}>
            Close
          </Button>
        </div>
      </div>
    </div>
  );
}
