import { X } from 'lucide-react';
import { Link } from 'react-router-dom';
import { Badge } from '../ui/Badge';
import { Button } from '../ui/Button';
import { formatCurrency, formatDateTime } from '../../lib/formatters';
import { useAuth } from '../../context/AuthContext';
import type { ProductDto } from '../../services/productService';

interface ProductDetailModalProps {
  product: ProductDto | null;
  currencyCode: string;
  onClose: () => void;
}

export function ProductDetailModal({
  product,
  currencyCode,
  onClose,
}: ProductDetailModalProps) {
  const { user } = useAuth();
  const isFinancialRole = user?.activeRole === 'OWNER' || user?.activeRole === 'ADMIN';
  if (!product) {
    return null;
  }

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/50 p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="product-detail-title"
    >
      <div className="w-full max-w-lg rounded-xl border border-slate-200 bg-white p-6 shadow-xl">
        <div className="flex items-start justify-between gap-3 border-b border-slate-100 pb-3">
          <div>
            <h2 id="product-detail-title" className="text-lg font-semibold text-slate-900">
              {product.name}
            </h2>
            <p className="mt-0.5 text-xs text-slate-500">SKU: {product.sku}</p>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="rounded-md p-1 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
            aria-label="Close product details"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <div className="mt-4 flex flex-wrap gap-2">
          <Badge tone={product.active ? 'success' : 'neutral'}>
            {product.active ? 'Active' : 'Inactive'}
          </Badge>
          {product.stockQuantity === 0 ? (
            <Badge tone="danger">Out of Stock</Badge>
          ) : product.lowStock ? (
            <Badge tone="warning">Low Stock</Badge>
          ) : (
            <Badge tone="success">In Stock</Badge>
          )}
          <Badge tone="brand">{product.categoryName || 'Uncategorized'}</Badge>
        </div>

        <dl className="mt-5 grid grid-cols-2 gap-4 text-sm">
          <div>
            <dt className="text-xs font-medium text-slate-500">Selling Price</dt>
            <dd className="mt-0.5 font-semibold text-slate-900">
              {formatCurrency(product.sellingPrice, currencyCode)}
            </dd>
          </div>
          {isFinancialRole && product.costPrice != null && (
            <div>
              <dt className="text-xs font-medium text-slate-500">Cost Price</dt>
              <dd className="mt-0.5 font-semibold text-slate-900">
                {formatCurrency(product.costPrice, currencyCode)}
              </dd>
            </div>
          )}
          <div>
            <dt className="text-xs font-medium text-slate-500">GST / Tax Rate</dt>
            <dd className="mt-0.5 font-semibold text-slate-900">
              {product.taxRatePercent ?? 0}% ({product.taxInclusive ? 'Inclusive' : 'Exclusive'})
            </dd>
          </div>
          <div>
            <dt className="text-xs font-medium text-slate-500">Stock Quantity</dt>
            <dd className="mt-0.5 font-semibold text-slate-900">
              {product.stockQuantity} {product.unit}
            </dd>
          </div>
          <div>
            <dt className="text-xs font-medium text-slate-500">Low-Stock Threshold</dt>
            <dd className="mt-0.5 font-semibold text-slate-900">
              {product.lowStockThreshold} {product.unit}
            </dd>
          </div>
          <div>
            <dt className="text-xs font-medium text-slate-500">Barcode</dt>
            <dd className="mt-0.5 text-slate-800">{product.barcode || '—'}</dd>
          </div>
          <div>
            <dt className="text-xs font-medium text-slate-500">Updated</dt>
            <dd className="mt-0.5 text-slate-800">{formatDateTime(product.updatedAt)}</dd>
          </div>
          <div className="col-span-2">
            <dt className="text-xs font-medium text-slate-500">Description</dt>
            <dd className="mt-0.5 text-slate-700">{product.description || 'No description'}</dd>
          </div>
        </dl>

        <div className="mt-6 flex items-center justify-between border-t border-slate-100 pt-4">
          <Link
            to={`/inventory?productId=${product.id}`}
            onClick={onClose}
            className="text-sm font-medium text-brand-600 hover:text-brand-700"
          >
            View Stock Ledger
          </Link>
          <Button variant="secondary" onClick={onClose}>
            Close
          </Button>
        </div>
      </div>
    </div>
  );
}
