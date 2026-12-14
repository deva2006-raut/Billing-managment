import { X } from 'lucide-react';
import { useEffect, useState, type FormEvent } from 'react';
import { Button } from '../ui/Button';
import { useToast } from '../../context/ToastContext';
import { extractErrorMessage } from '../../lib/formatters';
import {
  recordStockAdjustment,
  recordStockIn,
  recordStockOut,
} from '../../services/inventoryService';
import type { ProductDto } from '../../services/productService';

export type InventoryOperationMode = 'STOCK_IN' | 'STOCK_OUT' | 'ADJUSTMENT';

interface InventoryOperationModalProps {
  mode: InventoryOperationMode | null;
  products: ProductDto[];
  preselectedProductId?: string;
  onClose: () => void;
  onCompleted: () => Promise<void> | void;
}

const MODE_LABELS: Record<
  InventoryOperationMode,
  { title: string; qtyLabel: string; submitLabel: string }
> = {
  STOCK_IN: {
    title: 'Record Stock In',
    qtyLabel: 'Quantity to Add *',
    submitLabel: 'Confirm Stock In',
  },
  STOCK_OUT: {
    title: 'Record Stock Out',
    qtyLabel: 'Quantity to Remove *',
    submitLabel: 'Confirm Stock Out',
  },
  ADJUSTMENT: {
    title: 'Stock Count Adjustment',
    qtyLabel: 'New Exact Stock Quantity *',
    submitLabel: 'Apply Adjustment',
  },
};

export function InventoryOperationModal({
  mode,
  products,
  preselectedProductId = '',
  onClose,
  onCompleted,
}: InventoryOperationModalProps) {
  const { showToast } = useToast();
  const [productId, setProductId] = useState('');
  const [quantityValue, setQuantityValue] = useState('');
  const [reason, setReason] = useState('');
  const [formError, setFormError] = useState<string | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);

  const selectedProduct = products.find((p) => p.id === productId);

  useEffect(() => {
    if (!mode) {
      return;
    }
    const defaultId = preselectedProductId || products[0]?.id || '';
    setProductId(defaultId);
    const matching = products.find((p) => p.id === defaultId);
    setQuantityValue(mode === 'ADJUSTMENT' && matching ? String(matching.stockQuantity) : '');
    setReason('');
    setFormError(null);
  }, [mode, preselectedProductId, products]);

  if (!mode) {
    return null;
  }

  const labels = MODE_LABELS[mode];

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault();
    if (!productId) {
      setFormError('Please select a product.');
      return;
    }

    const trimmedQty = quantityValue.trim();
    if (!trimmedQty) {
      setFormError('Quantity is required.');
      return;
    }
    const parsedQty = Number(trimmedQty);
    if (!Number.isInteger(parsedQty)) {
      setFormError('Quantity must be a whole number.');
      return;
    }
    if (mode !== 'ADJUSTMENT' && parsedQty <= 0) {
      setFormError('Quantity must be greater than zero.');
      return;
    }
    if (mode === 'ADJUSTMENT' && parsedQty < 0) {
      setFormError('Adjusted quantity cannot be negative.');
      return;
    }
    if (mode === 'STOCK_OUT' && selectedProduct && parsedQty > selectedProduct.stockQuantity) {
      setFormError(
        `Insufficient stock: only ${selectedProduct.stockQuantity} ${selectedProduct.unit} available.`,
      );
      return;
    }

    const trimmedReason = reason.trim();
    if (trimmedReason.length < 2 || trimmedReason.length > 255) {
      setFormError('Reason is required (2 to 255 characters).');
      return;
    }

    setIsSubmitting(true);
    setFormError(null);
    try {
      if (mode === 'STOCK_IN') {
        await recordStockIn({ productId, quantity: parsedQty, reason: trimmedReason });
        showToast({
          tone: 'success',
          title: 'Stock added',
          description: `Added ${parsedQty} units to ${selectedProduct?.name ?? 'product'}.`,
        });
      } else if (mode === 'STOCK_OUT') {
        await recordStockOut({ productId, quantity: parsedQty, reason: trimmedReason });
        showToast({
          tone: 'success',
          title: 'Stock removed',
          description: `Removed ${parsedQty} units from ${selectedProduct?.name ?? 'product'}.`,
        });
      } else {
        await recordStockAdjustment({
          productId,
          newQuantity: parsedQty,
          reason: trimmedReason,
        });
        showToast({
          tone: 'success',
          title: 'Stock adjusted',
          description: `Updated ${selectedProduct?.name ?? 'product'} stock to ${parsedQty}.`,
        });
      }
      onClose();
      await onCompleted();
    } catch (err) {
      setFormError(extractErrorMessage(err, 'Failed to record stock movement.'));
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/50 p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="inventory-op-title"
    >
      <div className="w-full max-w-md rounded-xl border border-slate-200 bg-white p-6 shadow-xl">
        <div className="flex items-center justify-between border-b border-slate-100 pb-3">
          <h2 id="inventory-op-title" className="text-base font-semibold text-slate-900">
            {labels.title}
          </h2>
          <button
            type="button"
            onClick={onClose}
            className="rounded-md p-1 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
            aria-label="Close inventory modal"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="mt-4 space-y-4" noValidate>
          {formError && (
            <div
              role="alert"
              className="rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700"
            >
              {formError}
            </div>
          )}

          <div>
            <label
              htmlFor="inv-product-select"
              className="mb-1 block text-xs font-semibold uppercase tracking-wide text-slate-600"
            >
              Product *
            </label>
            <select
              id="inv-product-select"
              value={productId}
              onChange={(e) => setProductId(e.target.value)}
              className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-brand-500 focus:outline-none"
            >
              {products.length === 0 && <option value="">No active products</option>}
              {products.map((product) => (
                <option key={product.id} value={product.id}>
                  {product.name} ({product.sku}) — Stock: {product.stockQuantity}
                </option>
              ))}
            </select>
          </div>

          {selectedProduct && (
            <div className="rounded-lg bg-slate-50 px-3 py-2 text-xs text-slate-600">
              Current on hand:{' '}
              <span className="font-semibold text-slate-900">
                {selectedProduct.stockQuantity} {selectedProduct.unit}
              </span>
            </div>
          )}

          <div>
            <label
              htmlFor="inv-quantity"
              className="mb-1 block text-xs font-semibold uppercase tracking-wide text-slate-600"
            >
              {labels.qtyLabel}
            </label>
            <input
              id="inv-quantity"
              type="number"
              step="1"
              min={mode === 'ADJUSTMENT' ? 0 : 1}
              value={quantityValue}
              onChange={(e) => setQuantityValue(e.target.value)}
              placeholder={mode === 'ADJUSTMENT' ? '0' : '1'}
              className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-brand-500 focus:outline-none"
            />
          </div>

          <div>
            <label
              htmlFor="inv-reason"
              className="mb-1 block text-xs font-semibold uppercase tracking-wide text-slate-600"
            >
              Reason *
            </label>
            <textarea
              id="inv-reason"
              rows={2}
              value={reason}
              onChange={(e) => setReason(e.target.value)}
              placeholder="e.g. Supplier delivery PO-104 or Cycle count reconciliation"
              className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-brand-500 focus:outline-none"
            />
          </div>

          <div className="flex justify-end gap-2 pt-2">
            <Button variant="secondary" onClick={onClose} disabled={isSubmitting}>
              Cancel
            </Button>
            <Button type="submit" disabled={isSubmitting || products.length === 0}>
              {isSubmitting ? 'Saving...' : labels.submitLabel}
            </Button>
          </div>
        </form>
      </div>
    </div>
  );
}
