import { X } from 'lucide-react';
import { useEffect, useState, type FormEvent } from 'react';
import { Button } from '../ui/Button';
import { useToast } from '../../context/ToastContext';
import { extractErrorMessage } from '../../lib/formatters';
import type { CategoryDto } from '../../services/categoryService';
import {
  createProduct,
  updateProduct,
  type ProductDto,
} from '../../services/productService';

interface ProductFormModalProps {
  open: boolean;
  product: ProductDto | null;
  categories: CategoryDto[];
  onClose: () => void;
  onSaved: () => Promise<void> | void;
}

export function ProductFormModal({
  open,
  product,
  categories,
  onClose,
  onSaved,
}: ProductFormModalProps) {
  const { showToast } = useToast();
  const isEditing = Boolean(product);

  const [name, setName] = useState('');
  const [sku, setSku] = useState('');
  const [barcode, setBarcode] = useState('');
  const [categoryId, setCategoryId] = useState('');
  const [costPrice, setCostPrice] = useState('0.00');
  const [sellingPrice, setSellingPrice] = useState('');
  const [taxRatePercent, setTaxRatePercent] = useState('0');
  const [taxInclusive, setTaxInclusive] = useState(false);
  const [stockQuantity, setStockQuantity] = useState('0');
  const [lowStockThreshold, setLowStockThreshold] = useState('5');
  const [unit, setUnit] = useState('unit');
  const [description, setDescription] = useState('');
  const [active, setActive] = useState(true);
  const [formError, setFormError] = useState<string | null>(null);
  const [isSaving, setIsSaving] = useState(false);

  useEffect(() => {
    if (!open) {
      return;
    }
    if (product) {
      setName(product.name);
      setSku(product.sku);
      setBarcode(product.barcode ?? '');
      setCategoryId(product.categoryId ?? '');
      setCostPrice(String(product.costPrice ?? 0));
      setSellingPrice(String(product.sellingPrice ?? 0));
      setTaxRatePercent(String(product.taxRatePercent ?? 0));
      setTaxInclusive(Boolean(product.taxInclusive));
      setStockQuantity(String(product.stockQuantity ?? 0));
      setLowStockThreshold(String(product.lowStockThreshold ?? 5));
      setUnit(product.unit || 'unit');
      setDescription(product.description ?? '');
      setActive(product.active);
    } else {
      setName('');
      setSku('');
      setBarcode('');
      setCategoryId('');
      setCostPrice('0.00');
      setSellingPrice('');
      setTaxRatePercent('0');
      setTaxInclusive(false);
      setStockQuantity('0');
      setLowStockThreshold('5');
      setUnit('unit');
      setDescription('');
      setActive(true);
    }
    setFormError(null);
  }, [open, product]);

  if (!open) {
    return null;
  }

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault();
    const trimmedName = name.trim();
    const trimmedSku = sku.trim();
    const trimmedBarcode = barcode.trim();
    const trimmedUnit = unit.trim() || 'unit';
    const trimmedDesc = description.trim();

    if (trimmedName.length < 2 || trimmedName.length > 150) {
      setFormError('Product name must be between 2 and 150 characters.');
      return;
    }
    if (trimmedSku.length < 1 || trimmedSku.length > 64) {
      setFormError('SKU is required and must be at most 64 characters.');
      return;
    }
    const parsedSelling = Number(sellingPrice);
    if (sellingPrice.trim() === '' || Number.isNaN(parsedSelling) || parsedSelling < 0) {
      setFormError('Selling price must be a non-negative number.');
      return;
    }
    const parsedCost = costPrice.trim() === '' ? 0 : Number(costPrice);
    if (Number.isNaN(parsedCost) || parsedCost < 0) {
      setFormError('Cost price must be a non-negative number.');
      return;
    }
    const parsedTaxRate = taxRatePercent.trim() === '' ? 0 : Number(taxRatePercent);
    if (Number.isNaN(parsedTaxRate) || parsedTaxRate < 0 || parsedTaxRate > 100) {
      setFormError('GST / Tax rate must be between 0 and 100%.');
      return;
    }
    const parsedThreshold = Number(lowStockThreshold);
    if (!Number.isInteger(parsedThreshold) || parsedThreshold < 0) {
      setFormError('Low-stock threshold must be a whole number (0 or greater).');
      return;
    }
    const parsedStock = Number(stockQuantity);
    if (!isEditing && (!Number.isInteger(parsedStock) || parsedStock < 0)) {
      setFormError('Initial stock quantity must be a whole number (0 or greater).');
      return;
    }

    setIsSaving(true);
    setFormError(null);
    try {
      if (product) {
        await updateProduct(product.id, {
          name: trimmedName,
          sku: trimmedSku,
          barcode: trimmedBarcode || undefined,
          categoryId: categoryId || null,
          costPrice: parsedCost,
          sellingPrice: parsedSelling,
          taxRatePercent: parsedTaxRate,
          taxInclusive,
          lowStockThreshold: parsedThreshold,
          unit: trimmedUnit,
          description: trimmedDesc || undefined,
          active,
        });
        showToast({
          tone: 'success',
          title: 'Product updated',
          description: `"${trimmedName}" changes saved.`,
        });
      } else {
        await createProduct({
          name: trimmedName,
          sku: trimmedSku,
          barcode: trimmedBarcode || undefined,
          categoryId: categoryId || null,
          costPrice: parsedCost,
          sellingPrice: parsedSelling,
          taxRatePercent: parsedTaxRate,
          taxInclusive,
          stockQuantity: parsedStock,
          lowStockThreshold: parsedThreshold,
          unit: trimmedUnit,
          description: trimmedDesc || undefined,
        });
        showToast({
          tone: 'success',
          title: 'Product created',
          description: `"${trimmedName}" added to your catalog.`,
        });
      }
      onClose();
      await onSaved();
    } catch (err) {
      setFormError(extractErrorMessage(err, 'Failed to save product.'));
    } finally {
      setIsSaving(false);
    }
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center overflow-y-auto bg-slate-900/50 p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="product-form-title"
    >
      <div className="my-8 w-full max-w-2xl rounded-xl border border-slate-200 bg-white p-6 shadow-xl">
        <div className="flex items-center justify-between border-b border-slate-100 pb-3">
          <h2 id="product-form-title" className="text-base font-semibold text-slate-900">
            {isEditing ? 'Edit Product' : 'Add Product'}
          </h2>
          <button
            type="button"
            onClick={onClose}
            className="rounded-md p-1 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
            aria-label="Close product form"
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

          <div className="grid gap-4 sm:grid-cols-2">
            <div className="sm:col-span-2">
              <label
                htmlFor="product-name"
                className="mb-1 block text-xs font-semibold uppercase tracking-wide text-slate-600"
              >
                Product Name *
              </label>
              <input
                id="product-name"
                type="text"
                required
                value={name}
                onChange={(e) => setName(e.target.value)}
                placeholder="e.g. Arabica Espresso Beans 1kg"
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-brand-500 focus:outline-none"
              />
            </div>

            <div>
              <label
                htmlFor="product-sku"
                className="mb-1 block text-xs font-semibold uppercase tracking-wide text-slate-600"
              >
                SKU *
              </label>
              <input
                id="product-sku"
                type="text"
                required
                value={sku}
                onChange={(e) => setSku(e.target.value)}
                placeholder="e.g. COF-ESP-001"
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-brand-500 focus:outline-none"
              />
            </div>

            <div>
              <label
                htmlFor="product-barcode"
                className="mb-1 block text-xs font-semibold uppercase tracking-wide text-slate-600"
              >
                Barcode
              </label>
              <input
                id="product-barcode"
                type="text"
                value={barcode}
                onChange={(e) => setBarcode(e.target.value)}
                placeholder="Optional EAN / UPC"
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-brand-500 focus:outline-none"
              />
            </div>

            <div>
              <label
                htmlFor="product-category"
                className="mb-1 block text-xs font-semibold uppercase tracking-wide text-slate-600"
              >
                Category
              </label>
              <select
                id="product-category"
                value={categoryId}
                onChange={(e) => setCategoryId(e.target.value)}
                className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-brand-500 focus:outline-none"
              >
                <option value="">Uncategorized</option>
                {categories
                  .filter((cat) => cat.active || cat.id === categoryId)
                  .map((cat) => (
                    <option key={cat.id} value={cat.id}>
                      {cat.name}
                      {!cat.active ? ' (Inactive)' : ''}
                    </option>
                  ))}
              </select>
            </div>

            <div>
              <label
                htmlFor="product-unit"
                className="mb-1 block text-xs font-semibold uppercase tracking-wide text-slate-600"
              >
                Unit
              </label>
              <input
                id="product-unit"
                type="text"
                value={unit}
                onChange={(e) => setUnit(e.target.value)}
                placeholder="unit, kg, box, pcs"
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-brand-500 focus:outline-none"
              />
            </div>

            <div>
              <label
                htmlFor="product-cost-price"
                className="mb-1 block text-xs font-semibold uppercase tracking-wide text-slate-600"
              >
                Cost Price
              </label>
              <input
                id="product-cost-price"
                type="number"
                step="0.01"
                min="0"
                value={costPrice}
                onChange={(e) => setCostPrice(e.target.value)}
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-brand-500 focus:outline-none"
              />
            </div>

            <div>
              <label
                htmlFor="product-selling-price"
                className="mb-1 block text-xs font-semibold uppercase tracking-wide text-slate-600"
              >
                Selling Price *
              </label>
              <input
                id="product-selling-price"
                type="number"
                step="0.01"
                min="0"
                required
                value={sellingPrice}
                onChange={(e) => setSellingPrice(e.target.value)}
                placeholder="0.00"
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-brand-500 focus:outline-none"
              />
            </div>

            <div>
              <label
                htmlFor="product-tax-rate"
                className="mb-1 block text-xs font-semibold uppercase tracking-wide text-slate-600"
              >
                GST / Tax Rate (%)
              </label>
              <input
                id="product-tax-rate"
                type="number"
                step="0.01"
                min="0"
                max="100"
                value={taxRatePercent}
                onChange={(e) => setTaxRatePercent(e.target.value)}
                placeholder="0"
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-brand-500 focus:outline-none"
              />
            </div>

            <div className="flex items-end pb-2">
              <label className="flex items-center gap-2 text-sm text-slate-700">
                <input
                  type="checkbox"
                  checked={taxInclusive}
                  onChange={(e) => setTaxInclusive(e.target.checked)}
                  className="h-4 w-4 rounded border-slate-300 text-brand-600"
                />
                <span>Tax-inclusive price</span>
              </label>
            </div>

            {!isEditing && (
              <div>
                <label
                  htmlFor="product-stock-quantity"
                  className="mb-1 block text-xs font-semibold uppercase tracking-wide text-slate-600"
                >
                  Opening Stock
                </label>
                <input
                  id="product-stock-quantity"
                  type="number"
                  step="1"
                  min="0"
                  value={stockQuantity}
                  onChange={(e) => setStockQuantity(e.target.value)}
                  className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-brand-500 focus:outline-none"
                />
              </div>
            )}

            <div>
              <label
                htmlFor="product-low-stock-threshold"
                className="mb-1 block text-xs font-semibold uppercase tracking-wide text-slate-600"
              >
                Low-Stock Threshold
              </label>
              <input
                id="product-low-stock-threshold"
                type="number"
                step="1"
                min="0"
                value={lowStockThreshold}
                onChange={(e) => setLowStockThreshold(e.target.value)}
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-brand-500 focus:outline-none"
              />
            </div>

            {isEditing && (
              <div className="flex items-end pb-2">
                <label className="flex items-center gap-2 text-sm text-slate-700">
                  <input
                    type="checkbox"
                    checked={active}
                    onChange={(e) => setActive(e.target.checked)}
                    className="h-4 w-4 rounded border-slate-300 text-brand-600"
                  />
                  <span>Active product (stock: {product?.stockQuantity})</span>
                </label>
              </div>
            )}

            <div className="sm:col-span-2">
              <label
                htmlFor="product-description"
                className="mb-1 block text-xs font-semibold uppercase tracking-wide text-slate-600"
              >
                Description
              </label>
              <textarea
                id="product-description"
                rows={3}
                value={description}
                onChange={(e) => setDescription(e.target.value)}
                placeholder="Optional product specification or packaging details"
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-brand-500 focus:outline-none"
              />
            </div>
          </div>

          <div className="flex justify-end gap-2 border-t border-slate-100 pt-4">
            <Button variant="secondary" onClick={onClose} disabled={isSaving}>
              Cancel
            </Button>
            <Button type="submit" disabled={isSaving}>
              {isSaving ? 'Saving...' : isEditing ? 'Save Changes' : 'Create Product'}
            </Button>
          </div>
        </form>
      </div>
    </div>
  );
}
