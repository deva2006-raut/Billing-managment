import { Edit2, Eye, Package, Plus, Power, Search } from 'lucide-react';
import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { ProductDetailModal } from '../components/products/ProductDetailModal';
import { ProductFormModal } from '../components/products/ProductFormModal';
import { Badge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { Card, CardBody, CardHeader } from '../components/ui/Card';
import { ConfirmDialog } from '../components/ui/ConfirmDialog';
import { EmptyState } from '../components/ui/EmptyState';
import { PageHeader } from '../components/ui/PageHeader';
import { PaginationBar } from '../components/ui/PaginationBar';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { extractErrorMessage, formatCurrency } from '../lib/formatters';
import { listCategories, type CategoryDto, type PageResponse } from '../services/categoryService';
import {
  deactivateProduct,
  listProducts,
  type ProductDto,
} from '../services/productService';

type StatusFilter = 'ALL' | 'ACTIVE' | 'INACTIVE';

export function ProductsPage() {
  const { user } = useAuth();
  const { showToast } = useToast();
  const canManage = user?.activeRole === 'OWNER' || user?.activeRole === 'ADMIN';
  const activeBusiness = user?.memberships.find(
    (m) => m.businessId === user.activeBusinessId,
  );
  const currencyCode = activeBusiness?.currencyCode ?? 'USD';

  const [searchInput, setSearchInput] = useState('');
  const [appliedSearch, setAppliedSearch] = useState('');
  const [categoryId, setCategoryId] = useState('');
  const [statusFilter, setStatusFilter] = useState<StatusFilter>('ALL');
  const [lowStockOnly, setLowStockOnly] = useState(false);
  const [page, setPage] = useState(0);

  const [categories, setCategories] = useState<CategoryDto[]>([]);
  const [pageData, setPageData] = useState<PageResponse<ProductDto> | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);

  const [formOpen, setFormOpen] = useState(false);
  const [editingProduct, setEditingProduct] = useState<ProductDto | null>(null);
  const [detailProduct, setDetailProduct] = useState<ProductDto | null>(null);
  const [confirmTarget, setConfirmTarget] = useState<ProductDto | null>(null);
  const [isDeactivating, setIsDeactivating] = useState(false);

  const loadProducts = useCallback(async () => {
    setIsLoading(true);
    setLoadError(null);
    try {
      const [productsRes, categoriesRes] = await Promise.all([
        listProducts({
          search: appliedSearch || undefined,
          categoryId: categoryId || undefined,
          active: statusFilter === 'ALL' ? undefined : statusFilter === 'ACTIVE',
          lowStockOnly: lowStockOnly || undefined,
          page,
          size: 10,
        }),
        listCategories({ size: 100 }),
      ]);
      setPageData(productsRes);
      setCategories(categoriesRes.content);
    } catch (err) {
      setLoadError(extractErrorMessage(err, 'Failed to load products.'));
    } finally {
      setIsLoading(false);
    }
  }, [appliedSearch, categoryId, statusFilter, lowStockOnly, page]);

  useEffect(() => {
    void loadProducts();
  }, [loadProducts]);

  const handleSearchSubmit = (event: FormEvent) => {
    event.preventDefault();
    setPage(0);
    setAppliedSearch(searchInput.trim());
  };

  const handleConfirmDeactivate = async () => {
    if (!confirmTarget) {
      return;
    }
    setIsDeactivating(true);
    try {
      await deactivateProduct(confirmTarget.id);
      showToast({
        tone: 'success',
        title: 'Product deactivated',
        description: `"${confirmTarget.name}" marked inactive.`,
      });
      setConfirmTarget(null);
      await loadProducts();
    } catch (err) {
      showToast({
        tone: 'error',
        title: 'Failed to deactivate product',
        description: extractErrorMessage(err, 'Could not deactivate product.'),
      });
      setConfirmTarget(null);
    } finally {
      setIsDeactivating(false);
    }
  };

  return (
    <div>
      <PageHeader
        title="Products"
        subtitle="Manage catalog pricing, SKUs, barcodes, and category assignments."
        actions={
          canManage ? (
            <Button
              onClick={() => {
                setEditingProduct(null);
                setFormOpen(true);
              }}
            >
              <Plus className="h-4 w-4" aria-hidden="true" />
              Add Product
            </Button>
          ) : (
            <Badge tone="neutral">Read-only (Staff)</Badge>
          )
        }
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
                placeholder="Search by product name, SKU, or barcode..."
                aria-label="Search products"
                className="w-full rounded-lg border border-slate-300 py-2 pr-3 pl-9 text-sm text-slate-900 focus:border-brand-500 focus:outline-none"
              />
            </div>

            <div className="lg:col-span-3">
              <select
                value={categoryId}
                onChange={(e) => {
                  setPage(0);
                  setCategoryId(e.target.value);
                }}
                aria-label="Filter by category"
                className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700 focus:border-brand-500 focus:outline-none"
              >
                <option value="">All categories</option>
                {categories.map((cat) => (
                  <option key={cat.id} value={cat.id}>
                    {cat.name}
                  </option>
                ))}
              </select>
            </div>

            <div className="lg:col-span-2">
              <select
                value={statusFilter}
                onChange={(e) => {
                  setPage(0);
                  setStatusFilter(e.target.value as StatusFilter);
                }}
                aria-label="Filter by active status"
                className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700 focus:border-brand-500 focus:outline-none"
              >
                <option value="ALL">All statuses</option>
                <option value="ACTIVE">Active only</option>
                <option value="INACTIVE">Inactive only</option>
              </select>
            </div>

            <div className="flex items-center justify-between gap-2 lg:col-span-2">
              <label className="flex items-center gap-1.5 text-xs font-medium text-slate-700">
                <input
                  type="checkbox"
                  checked={lowStockOnly}
                  onChange={(e) => {
                    setPage(0);
                    setLowStockOnly(e.target.checked);
                  }}
                  className="h-4 w-4 rounded border-slate-300 text-brand-600"
                />
                <span>Low stock</span>
              </label>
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
          <Button variant="secondary" onClick={() => void loadProducts()}>
            Retry
          </Button>
        </div>
      )}

      {isLoading ? (
        <Card>
          <CardBody className="py-12 text-center text-sm text-slate-500">
            Loading products...
          </CardBody>
        </Card>
      ) : !pageData || pageData.content.length === 0 ? (
        <EmptyState
          icon={<Package className="h-6 w-6" />}
          title="No products found"
          description={
            appliedSearch || categoryId || statusFilter !== 'ALL' || lowStockOnly
              ? 'No products match the selected filters.'
              : 'Add your first product with SKU, pricing, and opening stock.'
          }
        />
      ) : (
        <Card>
          <CardHeader className="flex items-center justify-between">
            <h3 className="text-sm font-semibold text-slate-900">
              Product Catalog ({pageData.totalElements})
            </h3>
          </CardHeader>
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
              <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wider text-slate-500">
                <tr>
                  <th className="px-4 py-3">Product</th>
                  <th className="px-4 py-3">SKU / Barcode</th>
                  <th className="px-4 py-3">Category</th>
                  <th className="px-4 py-3 text-right">Selling Price</th>
                  <th className="px-4 py-3 text-right">Stock</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200 bg-white">
                {pageData.content.map((product) => (
                  <tr key={product.id} className="hover:bg-slate-50/70">
                    <td className="px-4 py-3">
                      <div className="font-medium text-slate-900">{product.name}</div>
                      <div className="text-xs text-slate-500">{product.unit}</div>
                    </td>
                    <td className="px-4 py-3 text-xs text-slate-600">
                      <div className="font-mono font-medium text-slate-800">{product.sku}</div>
                      {product.barcode && (
                        <div className="text-slate-500">{product.barcode}</div>
                      )}
                    </td>
                    <td className="px-4 py-3 text-slate-600">
                      {product.categoryName || 'Uncategorized'}
                    </td>
                    <td className="px-4 py-3 text-right font-medium text-slate-900">
                      {formatCurrency(product.sellingPrice, currencyCode)}
                    </td>
                    <td className="px-4 py-3 text-right">
                      <div className="flex items-center justify-end gap-2">
                        <span className="font-medium text-slate-900">
                          {product.stockQuantity}
                        </span>
                        {product.stockQuantity === 0 ? (
                          <Badge tone="danger">Out</Badge>
                        ) : product.lowStock ? (
                          <Badge tone="warning">Low</Badge>
                        ) : null}
                      </div>
                    </td>
                    <td className="px-4 py-3">
                      <Badge tone={product.active ? 'success' : 'neutral'}>
                        {product.active ? 'Active' : 'Inactive'}
                      </Badge>
                    </td>
                    <td className="px-4 py-3 text-right">
                      <div className="inline-flex items-center gap-1">
                        <Button
                          variant="ghost"
                          onClick={() => setDetailProduct(product)}
                          aria-label={`View ${product.name}`}
                        >
                          <Eye className="h-3.5 w-3.5" aria-hidden="true" />
                          View
                        </Button>
                        {canManage && (
                          <>
                            <Button
                              variant="ghost"
                              onClick={() => {
                                setEditingProduct(product);
                                setFormOpen(true);
                              }}
                              aria-label={`Edit ${product.name}`}
                            >
                              <Edit2 className="h-3.5 w-3.5" aria-hidden="true" />
                              Edit
                            </Button>
                            {product.active && (
                              <Button
                                variant="ghost"
                                onClick={() => setConfirmTarget(product)}
                                className="text-rose-600 hover:bg-rose-50 hover:text-rose-700"
                                aria-label={`Deactivate ${product.name}`}
                              >
                                <Power className="h-3.5 w-3.5" aria-hidden="true" />
                                Deactivate
                              </Button>
                            )}
                          </>
                        )}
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

      <ProductFormModal
        open={formOpen}
        product={editingProduct}
        categories={categories}
        onClose={() => setFormOpen(false)}
        onSaved={loadProducts}
      />

      <ProductDetailModal
        product={detailProduct}
        currencyCode={currencyCode}
        onClose={() => setDetailProduct(null)}
      />

      <ConfirmDialog
        open={Boolean(confirmTarget)}
        title="Deactivate product"
        message={
          confirmTarget
            ? `Deactivate "${confirmTarget.name}" (${confirmTarget.sku})? Existing inventory history will be preserved.`
            : ''
        }
        confirmLabel="Deactivate"
        isSubmitting={isDeactivating}
        onConfirm={() => void handleConfirmDeactivate()}
        onCancel={() => setConfirmTarget(null)}
      />
    </div>
  );
}
