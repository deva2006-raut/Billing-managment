import { Ban, CheckCircle, CreditCard, Download, Printer, X } from 'lucide-react';
import { useEffect, useState, type FormEvent } from 'react';
import { Badge } from '../ui/Badge';
import { Button } from '../ui/Button';
import { useAuth } from '../../context/AuthContext';
import { useToast } from '../../context/ToastContext';
import { extractErrorMessage, formatCurrency, formatDateTime } from '../../lib/formatters';
import {
  cancelInvoice,
  downloadInvoicePdf,
  getInvoice,
  issueInvoice,
  recordInvoicePayment,
  type InvoiceDto,
  type PaymentMethod,
} from '../../services/billingService';

interface InvoiceDetailModalProps {
  invoice: InvoiceDto | null;
  onClose: () => void;
  onUpdated: (updated: InvoiceDto) => Promise<void> | void;
}

const STATUS_TONE: Record<
  InvoiceDto['status'],
  'success' | 'warning' | 'danger' | 'brand' | 'neutral'
> = {
  PAID: 'success',
  PARTIALLY_PAID: 'warning',
  ISSUED: 'brand',
  DRAFT: 'neutral',
  CANCELLED: 'danger',
  VOID: 'danger',
};

export function InvoiceDetailModal({
  invoice,
  onClose,
  onUpdated,
}: InvoiceDetailModalProps) {
  const { user } = useAuth();
  const { showToast } = useToast();
  const canCancel = user?.activeRole === 'OWNER' || user?.activeRole === 'ADMIN';

  const [paymentOpen, setPaymentOpen] = useState(false);
  const [payAmount, setPayAmount] = useState('');
  const [payMethod, setPayMethod] = useState<PaymentMethod>('CASH');
  const [payRef, setPayRef] = useState('');
  const [payNotes, setPayNotes] = useState('');

  const [cancelOpen, setCancelOpen] = useState(false);
  const [cancelReason, setCancelReason] = useState('');

  const [actionError, setActionError] = useState<string | null>(null);
  const [isWorking, setIsWorking] = useState(false);

  useEffect(() => {
    setPaymentOpen(false);
    setPayAmount('');
    setPayMethod('CASH');
    setPayRef('');
    setPayNotes('');
    setCancelOpen(false);
    setCancelReason('');
    setActionError(null);
  }, [invoice?.id]);

  if (!invoice) {
    return null;
  }

  const currency = invoice.currencyCode || 'USD';
  const canCollectPayment =
    (invoice.status === 'ISSUED' || invoice.status === 'PARTIALLY_PAID') &&
    invoice.balanceDue > 0;
  const canCancelInvoice =
    canCancel && invoice.status !== 'CANCELLED' && invoice.status !== 'VOID';

  const handleDownloadPdf = async () => {
    try {
      await downloadInvoicePdf(invoice.id, invoice.invoiceNumber);
      showToast({
        tone: 'success',
        title: 'PDF downloaded',
        description: `${invoice.invoiceNumber}.pdf saved.`,
      });
    } catch (err) {
      showToast({
        tone: 'error',
        title: 'PDF export failed',
        description: extractErrorMessage(err, 'Could not download invoice PDF.'),
      });
    }
  };

  const handleIssueDraft = async () => {
    setIsWorking(true);
    setActionError(null);
    try {
      const updated = await issueInvoice(invoice.id);
      showToast({
        tone: 'success',
        title: 'Invoice issued',
        description: `${updated.invoiceNumber} is now ISSUED and stock has been deducted.`,
      });
      await onUpdated(updated);
    } catch (err) {
      setActionError(extractErrorMessage(err, 'Failed to issue draft invoice.'));
    } finally {
      setIsWorking(false);
    }
  };

  const handlePaymentSubmit = async (event: FormEvent) => {
    event.preventDefault();
    const numericAmount = Number(payAmount);
    if (Number.isNaN(numericAmount) || numericAmount <= 0) {
      setActionError('Payment amount must be greater than zero.');
      return;
    }
    if (numericAmount > invoice.balanceDue) {
      setActionError(
        `Payment cannot exceed outstanding balance (${formatCurrency(invoice.balanceDue, currency)}).`,
      );
      return;
    }

    setIsWorking(true);
    setActionError(null);
    try {
      await recordInvoicePayment(invoice.id, {
        amount: numericAmount,
        paymentMethod: payMethod,
        referenceCode: payRef.trim() || undefined,
        notes: payNotes.trim() || undefined,
      });
      showToast({
        tone: 'success',
        title: 'Payment recorded',
        description: `${formatCurrency(numericAmount, currency)} collected via ${payMethod}.`,
      });
      setPaymentOpen(false);
      setPayAmount('');
      setPayRef('');
      setPayNotes('');
      const refreshed = await getInvoice(invoice.id);
      await onUpdated(refreshed);
    } catch (err) {
      setActionError(extractErrorMessage(err, 'Failed to record payment.'));
    } finally {
      setIsWorking(false);
    }
  };

  const handleCancelSubmit = async (event: FormEvent) => {
    event.preventDefault();
    const trimmed = cancelReason.trim();
    if (trimmed.length < 2) {
      setActionError('Please enter a cancellation reason.');
      return;
    }

    setIsWorking(true);
    setActionError(null);
    try {
      const updated = await cancelInvoice(invoice.id, trimmed);
      showToast({
        tone: 'success',
        title: 'Invoice cancelled',
        description: `${updated.invoiceNumber} cancelled and stock restored.`,
      });
      setCancelOpen(false);
      setCancelReason('');
      await onUpdated(updated);
    } catch (err) {
      setActionError(extractErrorMessage(err, 'Failed to cancel invoice.'));
    } finally {
      setIsWorking(false);
    }
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center overflow-y-auto bg-slate-900/50 p-4 print:static print:bg-white print:p-0"
      role="dialog"
      aria-modal="true"
      aria-labelledby="invoice-detail-title"
    >
      <div className="my-6 w-full max-w-4xl rounded-xl border border-slate-200 bg-white p-6 shadow-xl print:my-0 print:border-0 print:shadow-none">
        <div className="flex flex-wrap items-start justify-between gap-3 border-b border-slate-200 pb-4">
          <div>
            <div className="flex items-center gap-2">
              <h2 id="invoice-detail-title" className="text-xl font-bold text-slate-900">
                Invoice {invoice.invoiceNumber}
              </h2>
              <Badge tone={STATUS_TONE[invoice.status]}>{invoice.status}</Badge>
              <Badge tone="neutral">
                {invoice.supplyType === 'INTER_STATE' ? 'IGST (Inter-State)' : 'CGST + SGST (Intra-State)'}
              </Badge>
            </div>
            <p className="mt-1 text-xs text-slate-500">
              Issued: {formatDateTime(invoice.issuedAt)}
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-2 print:hidden">
            <Button variant="secondary" onClick={() => void handleDownloadPdf()}>
              <Download className="h-4 w-4" aria-hidden="true" />
              Download PDF
            </Button>
            <Button variant="secondary" onClick={() => window.print()}>
              <Printer className="h-4 w-4" aria-hidden="true" />
              Print
            </Button>
            {invoice.status === 'DRAFT' && (
              <Button onClick={() => void handleIssueDraft()} disabled={isWorking}>
                <CheckCircle className="h-4 w-4" aria-hidden="true" />
                Issue Invoice
              </Button>
            )}
            {canCollectPayment && (
              <Button
                onClick={() => {
                  setPayAmount(String(invoice.balanceDue));
                  setPaymentOpen((v) => !v);
                  setCancelOpen(false);
                }}
              >
                <CreditCard className="h-4 w-4" aria-hidden="true" />
                Record Payment
              </Button>
            )}
            {canCancelInvoice && (
              <Button
                variant="secondary"
                className="border-rose-200 text-rose-700 hover:bg-rose-50"
                onClick={() => {
                  setCancelOpen((v) => !v);
                  setPaymentOpen(false);
                }}
              >
                <Ban className="h-4 w-4" aria-hidden="true" />
                Cancel Invoice
              </Button>
            )}
            <button
              type="button"
              onClick={onClose}
              className="rounded-md p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
              aria-label="Close invoice details"
            >
              <X className="h-4 w-4" />
            </button>
          </div>
        </div>

        {actionError && (
          <div
            role="alert"
            className="mt-4 rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700 print:hidden"
          >
            {actionError}
          </div>
        )}

        {paymentOpen && (
          <form
            onSubmit={handlePaymentSubmit}
            className="mt-4 rounded-xl border border-brand-200 bg-brand-50/40 p-4 print:hidden"
            noValidate
          >
            <h3 className="text-sm font-semibold text-slate-900">Record Payment</h3>
            <div className="mt-3 grid gap-3 sm:grid-cols-4">
              <div>
                <label className="mb-1 block text-xs font-medium text-slate-600">
                  Amount (Due: {formatCurrency(invoice.balanceDue, currency)}) *
                </label>
                <input
                  type="number"
                  step="0.01"
                  min="0.01"
                  value={payAmount}
                  onChange={(e) => setPayAmount(e.target.value)}
                  className="w-full rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm"
                />
              </div>
              <div>
                <label className="mb-1 block text-xs font-medium text-slate-600">Method *</label>
                <select
                  value={payMethod}
                  onChange={(e) => setPayMethod(e.target.value as PaymentMethod)}
                  className="w-full rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm"
                >
                  <option value="CASH">Cash</option>
                  <option value="UPI">UPI</option>
                  <option value="CARD">Card</option>
                  <option value="BANK_TRANSFER">Bank Transfer</option>
                </select>
              </div>
              <div>
                <label className="mb-1 block text-xs font-medium text-slate-600">
                  Reference Code
                </label>
                <input
                  type="text"
                  value={payRef}
                  onChange={(e) => setPayRef(e.target.value)}
                  placeholder="Txn / Receipt #"
                  className="w-full rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm"
                />
              </div>
              <div className="flex items-end gap-2">
                <Button type="submit" disabled={isWorking}>
                  {isWorking ? 'Saving...' : 'Save Payment'}
                </Button>
                <Button variant="secondary" onClick={() => setPaymentOpen(false)}>
                  Cancel
                </Button>
              </div>
            </div>
          </form>
        )}

        {cancelOpen && (
          <form
            onSubmit={handleCancelSubmit}
            className="mt-4 rounded-xl border border-rose-200 bg-rose-50/50 p-4 print:hidden"
            noValidate
          >
            <h3 className="text-sm font-semibold text-rose-900">
              Confirm Invoice Cancellation & Stock Restoration
            </h3>
            <p className="mt-1 text-xs text-rose-700">
              Cancelling restores deducted inventory back to active stock via a RETURN audit transaction.
            </p>
            <div className="mt-3 flex flex-col gap-2 sm:flex-row">
              <input
                type="text"
                value={cancelReason}
                onChange={(e) => setCancelReason(e.target.value)}
                placeholder="Reason for cancellation (required)..."
                className="flex-1 rounded-lg border border-rose-300 bg-white px-3 py-1.5 text-sm"
              />
              <Button
                type="submit"
                disabled={isWorking}
                className="bg-rose-600 hover:bg-rose-700"
              >
                {isWorking ? 'Cancelling...' : 'Confirm Cancel'}
              </Button>
              <Button variant="secondary" onClick={() => setCancelOpen(false)}>
                Keep Invoice
              </Button>
            </div>
          </form>
        )}

        <div className="mt-5 grid gap-4 rounded-lg bg-slate-50 p-4 text-xs sm:grid-cols-2">
          <div>
            <p className="font-semibold uppercase tracking-wide text-slate-500">From (Business Snapshot)</p>
            <p className="mt-1 text-sm font-semibold text-slate-900">
              {invoice.businessName || 'SmartBiz Merchant'}
            </p>
            {invoice.businessAddress && <p className="text-slate-600">{invoice.businessAddress}</p>}
            {invoice.businessGstin && (
              <p className="mt-0.5 font-mono text-slate-700">GSTIN: {invoice.businessGstin}</p>
            )}
            {invoice.businessStateCode && (
              <p className="text-slate-600">State Code: {invoice.businessStateCode}</p>
            )}
          </div>
          <div>
            <p className="font-semibold uppercase tracking-wide text-slate-500">Billed To (Customer Snapshot)</p>
            <p className="mt-1 text-sm font-semibold text-slate-900">
              {invoice.customerName || 'Walk-in Customer'}
            </p>
            {invoice.customerAddress && <p className="text-slate-600">{invoice.customerAddress}</p>}
            {(invoice.customerPhone || invoice.customerEmail) && (
              <p className="text-slate-600">
                {[invoice.customerPhone, invoice.customerEmail].filter(Boolean).join(' • ')}
              </p>
            )}
            {invoice.customerGstin && (
              <p className="mt-0.5 font-mono text-slate-700">GSTIN: {invoice.customerGstin}</p>
            )}
            {invoice.customerStateCode && (
              <p className="text-slate-600">Supply State: {invoice.customerStateCode}</p>
            )}
          </div>
        </div>

        <div className="mt-5 overflow-x-auto rounded-lg border border-slate-200">
          <table className="min-w-full divide-y divide-slate-200 text-left text-xs">
            <thead className="bg-slate-50 font-semibold uppercase text-slate-500">
              <tr>
                <th className="px-3 py-2.5">Item</th>
                <th className="px-3 py-2.5 text-right">Qty</th>
                <th className="px-3 py-2.5 text-right">Unit Price</th>
                <th className="px-3 py-2.5 text-right">Discount</th>
                <th className="px-3 py-2.5 text-right">Taxable</th>
                <th className="px-3 py-2.5 text-right">GST</th>
                <th className="px-3 py-2.5 text-right">Total</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-200 bg-white">
              {invoice.items.map((item) => (
                <tr key={item.id}>
                  <td className="px-3 py-2.5">
                    <div className="font-medium text-slate-900">{item.productName}</div>
                    <div className="text-slate-500">
                      {item.sku || ''} {item.unit ? `• ${item.unit}` : ''}
                    </div>
                  </td>
                  <td className="px-3 py-2.5 text-right text-slate-900">{item.quantity}</td>
                  <td className="px-3 py-2.5 text-right text-slate-700">
                    {formatCurrency(item.unitPrice, currency)}
                  </td>
                  <td className="px-3 py-2.5 text-right text-slate-700">
                    {formatCurrency(item.discountAmount, currency)}
                  </td>
                  <td className="px-3 py-2.5 text-right text-slate-700">
                    {formatCurrency(item.taxableAmount, currency)}
                  </td>
                  <td className="px-3 py-2.5 text-right text-slate-700">
                    {formatCurrency(item.taxAmount, currency)} ({item.taxRatePercent}%)
                  </td>
                  <td className="px-3 py-2.5 text-right font-semibold text-slate-900">
                    {formatCurrency(item.lineTotal, currency)}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>

        <div className="mt-5 grid gap-5 sm:grid-cols-2">
          <div>
            <h3 className="text-xs font-semibold uppercase tracking-wide text-slate-500">
              Payment History
            </h3>
            {invoice.payments.length === 0 ? (
              <p className="mt-2 text-xs text-slate-500">No payments recorded yet.</p>
            ) : (
              <ul className="mt-2 space-y-2 text-xs">
                {invoice.payments.map((p) => (
                  <li
                    key={p.id}
                    className="flex items-center justify-between rounded-lg border border-slate-200 px-3 py-2"
                  >
                    <div>
                      <span className="font-semibold text-slate-900">{p.paymentMethod}</span>
                      {p.referenceCode && (
                        <span className="ml-2 font-mono text-slate-500">{p.referenceCode}</span>
                      )}
                      <div className="text-[11px] text-slate-500">
                        {formatDateTime(p.paidAt)} • {p.recordedByName || 'User'}
                      </div>
                    </div>
                    <span className="font-semibold text-emerald-700">
                      {formatCurrency(p.amount, currency)}
                    </span>
                  </li>
                ))}
              </ul>
            )}
            {invoice.cancellationReason && (
              <div className="mt-3 space-y-1 rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-800">
                <div>
                  <strong>Cancelled:</strong> {invoice.cancellationReason}
                </div>
                {invoice.payments.length > 0 && (
                  <div className="text-amber-800">
                    Historical payments remain recorded for audit purposes and are excluded from active
                    revenue/cash analytics. Automated refund processing is not supported.
                  </div>
                )}
              </div>
            )}
          </div>

          <dl className="space-y-1.5 rounded-lg border border-slate-200 bg-slate-50 p-4 text-sm">
            <div className="flex justify-between">
              <dt className="text-slate-600">Subtotal (Gross)</dt>
              <dd className="font-medium text-slate-900">
                {formatCurrency(invoice.subtotal, currency)}
              </dd>
            </div>
            <div className="flex justify-between">
              <dt className="text-slate-600">Discount</dt>
              <dd className="font-medium text-slate-900">
                -{formatCurrency(invoice.discountAmount, currency)}
              </dd>
            </div>
            <div className="flex justify-between">
              <dt className="text-slate-600">Taxable Amount</dt>
              <dd className="font-medium text-slate-900">
                {formatCurrency(invoice.taxableAmount, currency)}
              </dd>
            </div>
            {invoice.supplyType === 'INTER_STATE' ? (
              <div className="flex justify-between">
                <dt className="text-slate-600">IGST</dt>
                <dd className="font-medium text-slate-900">
                  {formatCurrency(invoice.igstAmount, currency)}
                </dd>
              </div>
            ) : (
              <>
                <div className="flex justify-between">
                  <dt className="text-slate-600">CGST</dt>
                  <dd className="font-medium text-slate-900">
                    {formatCurrency(invoice.cgstAmount, currency)}
                  </dd>
                </div>
                <div className="flex justify-between">
                  <dt className="text-slate-600">SGST</dt>
                  <dd className="font-medium text-slate-900">
                    {formatCurrency(invoice.sgstAmount, currency)}
                  </dd>
                </div>
              </>
            )}
            <div className="flex justify-between border-t border-slate-200 pt-2 text-base font-bold text-slate-900">
              <dt>Grand Total</dt>
              <dd>{formatCurrency(invoice.totalAmount, currency)}</dd>
            </div>
            <div className="flex justify-between text-xs text-emerald-700">
              <dt>Paid Amount</dt>
              <dd className="font-semibold">{formatCurrency(invoice.paidAmount, currency)}</dd>
            </div>
            <div className="flex justify-between text-xs text-amber-700">
              <dt>Balance Due</dt>
              <dd className="font-semibold">{formatCurrency(invoice.balanceDue, currency)}</dd>
            </div>
          </dl>
        </div>
      </div>
    </div>
  );
}
