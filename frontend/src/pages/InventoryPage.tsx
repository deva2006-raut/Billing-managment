import { ArrowDownLeft, ArrowUpRight, Boxes, Search, SlidersHorizontal } from 'lucide-react';
import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { useSearchParams } from 'react-router-dom';
import {
  InventoryOperationModal,
  type InventoryOperationMode,
} from '../components/inventory/InventoryOperationModal';
import { Badge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { Card, CardBody, CardHeader } from '../components/ui/Card';
import { EmptyState } from '../components/ui/EmptyState';
import { PageHeader } from '../components/ui/PageHeader';
import { PaginationBar } from '../components/ui/PaginationBar';
import { useAuth } from '../context/AuthContext';
import { extractErrorMessage, formatCurrency, formatDateTime } from '../lib/formatters';
import { listCategories, type CategoryDto, type PageResponse } from '../services/categoryService';
import {
  getInventoryOverview,
  listInventoryTransactions,
  type InventoryOverviewDto,
  type InventoryTransactionDto,
  type InventoryTransactionType,
} from '../services/inventoryService';
import { listProducts, type ProductDto } from '../services/productService';

const TX_BADGE_TONE: Record<
  InventoryTransactionType,
  'success' | 'danger' | 'warning' | 'brand' | 'neutral'
> = {
  STOCK_IN: 'success',
  RESTOCK: 'success',
  RETURN: 'success',
  INITIAL: 'brand',
  STOCK_OUT: 'danger',
  SALE: 'danger',
  ADJUSTMENT: 'warning',
};

export function InventoryPage() {
  const { user } = useAuth();
  const [searchParams] = useSearchParams();
  const canAdjust = user?.activeRole === 'OWNER' || user?.activeRole === 'ADMIN';
  const activeBusiness = user?.memberships.find(
    (m) => m.businessId === user.activeBusinessId,
  );
  const currencyCode = activeBusiness?.currencyCode ?? 'USD';

  const [overview, setOverview] = useState<InventoryOverviewDto | null>(null);
  const [categories, setCategories] = useState<CategoryDto[]>([]);
  const [activeProducts, setActiveProducts] = useState<ProductDto[]>([]);
  const [stockSearchInput, setStockSearchInput] = useState('');
  const [stockAppliedSearch, setStockAppliedSearch] = useState('');
  const [stockCategoryId, setStockCategoryId] = useState('');
  const [lowStockOnly, setLowStockOnly] = useState(false);
  const [stockPage, setStockPage] = useState(0);

  const [txPageData, setTxPageData] =
    useState<PageResponse<InventoryTransactionDto> | null>(null);
  const [txProductId, setTxProductId] = useState(() => searchParams.get('productId') ?? '');
  const [txType, setTxType] = useState<InventoryTransactionType | ''>('');
  const [txFrom, setTxFrom] = useState('');
  const [txTo, setTxTo] = useState('');
  const [txPage, setTxPage] = useState(0);

  const [isLoadingOverview, setIsLoadingOverview] = useState(true);
  const [isLoadingTx, setIsLoadingTx] = useState(true);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  const [opMode, setOpMode] = useState<InventoryOperationMode | null>(null);
  const [opProductId, setOpProductId] = useState('');

  const loadOverviewAndCatalog = useCallback(async () => {
    setIsLoadingOverview(true);
    setErrorMessage(null);
    try {
      const [overviewRes, categoriesRes, activeProductsRes] = await Promise.all([
        getInventoryOverview({
          search: stockAppliedSearch || undefined,
          categoryId: stockCategoryId || undefined,
          lowStockOnly: lowStockOnly || undefined,
          page: stockPage,
          size: 10,
        }),
        listCategories({ size: 100 }),
        listProducts({ active: true, size: 100 }),
      ]);
      setOverview(overviewRes);
      setCategories(categoriesRes.content);
      setActiveProducts(activeProductsRes.content);
    } catch (err) {
      setErrorMessage(extractErrorMessage(err, 'Failed to load inventory overview.'));
    } finally {
      setIsLoadingOverview(false);
    }
  }, [stockAppliedSearch, stockCategoryId, lowStockOnly, stockPage]);

  const loadTransactions = useCallback(async () => {
    setIsLoadingTx(true);
    try {
      const res = await listInventoryTransactions({
        productId: txProductId || undefined,
        type: txType,
        from: txFrom || undefined,
        to: txTo || undefined,
        page: txPage,
        size: 10,
      });
      setTxPageData(res);
    } catch (err) {
      setErrorMessage(extractErrorMessage(err, 'Failed to load inventory history.'));
    } finally {
      setIsLoadingTx(false);
    }
  }, [txProductId, txType, txFrom, txTo, txPage]);

  useEffect(() => {
    void loadOverviewAndCatalog();
  }, [loadOverviewAndCatalog]);

  useEffect(() => {
    void loadTransactions();
  }, [loadTransactions]);

  const handleStockSearchSubmit = (event: FormEvent) => {
    event.preventDefault();
    setStockPage(0);
    setStockAppliedSearch(stockSearchInput.trim());
  };

  const openOperationModal = (mode: InventoryOperationMode, productId = '') => {
    setOpProductId(productId);
    setOpMode(mode);
  };

  const refreshAll = async () => {
    await Promise.all([loadOverviewAndCatalog(), loadTransactions()]);
  };

  return (
    <div>
      <PageHeader
        title="Inventory & Stock Ledger"
        subtitle="Track real-time stock balances, low-stock alerts, and transactional movement history."
        actions={
          <div className="flex flex-wrap items-center gap-2">
            <Button onClick={() => openOperationModal('STOCK_IN')}>
              <ArrowDownLeft className="h-4 w-4" aria-hidden="true" />
              Stock In
            </Button>
            <Button variant="secondary" onClick={() => openOperationModal('STOCK_OUT')}>
              <ArrowUpRight className="h-4 w-4" aria-hidden="true" />
              Stock Out
            </Button>
            {canAdjust && (
              <Button variant="secondary" onClick={() => openOperationModal('ADJUSTMENT')}>
                <SlidersHorizontal className="h-4 w-4" aria-hidden="true" />
                Adjust Stock
              </Button>
            )}
          </div>
        }
      />

      {errorMessage && (
        <div
          role="alert"
          className="mb-6 flex items-center justify-between rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800"
        >
          <span>{errorMessage}</span>
          <Button variant="secondary" onClick={() => void refreshAll()}>
            Retry
          </Button>
        </div>
      )}

      {overview && (
        <div className="mb-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <Card>
            <CardBody>
              <p className="text-xs font-medium uppercase tracking-wide text-slate-500">
                Active Products
              </p>
              <p className="mt-1 text-2xl font-semibold text-slate-900">
                {overview.totalActiveProducts}
              </p>
              <p className="mt-1 text-xs text-slate-500">
                {overview.totalUnitsOnHand} total units on hand
              </p>
            </CardBody>
          </Card>
          <Card>
            <CardBody>
              <p className="text-xs font-medium uppercase tracking-wide text-slate-500">
                Low-Stock Items
              </p>
              <p className="mt-1 text-2xl font-semibold text-amber-600">
                {overview.lowStockCount}
              </p>
              <p className="mt-1 text-xs text-slate-500">At or below threshold</p>
            </CardBody>
          </Card>
          <Card>
            <CardBody>
              <p className="text-xs font-medium uppercase tracking-wide text-slate-500">
                Out of Stock
              </p>
              <p className="mt-1 text-2xl font-semibold text-rose-600">
                {overview.outOfStockCount}
              </p>
              <p className="mt-1 text-xs text-slate-500">Zero units remaining</p>
            </CardBody>
          </Card>
          <Card>
            <CardBody>
              <p className="text-xs font-medium uppercase tracking-wide text-slate-500">
                Retail Inventory Value
              </p>
              <p className="mt-1 text-2xl font-semibold text-slate-900">
                {formatCurrency(overview.totalSellingValue, currencyCode)}
              </p>
              {canAdjust && overview.totalCostValue != null && (
                <p className="mt-1 text-xs text-slate-500">
                  Cost: {formatCurrency(overview.totalCostValue, currencyCode)}
                </p>
              )}
            </CardBody>
          </Card>
        </div>
      )}

      <Card className="mb-8">
        <CardHeader className="flex flex-col gap-3 lg:flex-row lg:items-center lg:justify-between">
          <div>
            <h3 className="text-base font-semibold text-slate-900">Current Stock Levels</h3>
            <p className="text-xs text-slate-500">
              Active business inventory filtered by category and reorder thresholds.
            </p>
          </div>
          <form onSubmit={handleStockSearchSubmit} className="flex flex-wrap items-center gap-2">
            <div className="relative">
              <Search
                className="pointer-events-none absolute top-2.5 left-3 h-4 w-4 text-slate-400"
                aria-hidden="true"
              />
              <input
                type="search"
                value={stockSearchInput}
                onChange={(e) => setStockSearchInput(e.target.value)}
                placeholder="Search SKU, name, barcode..."
                aria-label="Search inventory stock"
                className="rounded-lg border border-slate-300 py-1.5 pr-3 pl-9 text-sm text-slate-900 focus:border-brand-500 focus:outline-none"
              />
            </div>
            <select
              value={stockCategoryId}
              onChange={(e) => {
                setStockPage(0);
                setStockCategoryId(e.target.value);
              }}
              aria-label="Filter stock by category"
              className="rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm text-slate-700 focus:border-brand-500 focus:outline-none"
            >
              <option value="">All categories</option>
              {categories.map((cat) => (
                <option key={cat.id} value={cat.id}>
                  {cat.name}
                </option>
              ))}
            </select>
            <label className="flex items-center gap-1.5 text-xs font-medium text-slate-700">
              <input
                type="checkbox"
                checked={lowStockOnly}
                onChange={(e) => {
                  setStockPage(0);
                  setLowStockOnly(e.target.checked);
                }}
                className="h-4 w-4 rounded border-slate-300 text-brand-600"
              />
              <span>Low stock only</span>
            </label>
            <Button type="submit" variant="secondary">
              Filter
            </Button>
          </form>
        </CardHeader>

        {isLoadingOverview ? (
          <CardBody className="py-10 text-center text-sm text-slate-500">
            Loading stock overview...
          </CardBody>
        ) : !overview || overview.products.content.length === 0 ? (
          <CardBody className="py-10 text-center text-sm text-slate-500">
            No matching active products in inventory.
          </CardBody>
        ) : (
          <>
            <div className="overflow-x-auto">
              <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
                <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wider text-slate-500">
                  <tr>
                    <th className="px-4 py-3">Product</th>
                    <th className="px-4 py-3">SKU</th>
                    <th className="px-4 py-3 text-right">On Hand</th>
                    <th className="px-4 py-3 text-right">Threshold</th>
                    <th className="px-4 py-3">Health</th>
                    <th className="px-4 py-3 text-right">Quick Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-200 bg-white">
                  {overview.products.content.map((item) => (
                    <tr key={item.id} className="hover:bg-slate-50/70">
                      <td className="px-4 py-3 font-medium text-slate-900">{item.name}</td>
                      <td className="px-4 py-3 font-mono text-xs text-slate-600">{item.sku}</td>
                      <td className="px-4 py-3 text-right font-semibold text-slate-900">
                        {item.stockQuantity} {item.unit}
                      </td>
                      <td className="px-4 py-3 text-right text-slate-600">
                        {item.lowStockThreshold}
                      </td>
                      <td className="px-4 py-3">
                        {item.stockQuantity === 0 ? (
                          <Badge tone="danger">Out of Stock</Badge>
                        ) : item.lowStock ? (
                          <Badge tone="warning">Low Stock</Badge>
                        ) : (
                          <Badge tone="success">Healthy</Badge>
                        )}
                      </td>
                      <td className="px-4 py-3 text-right">
                        <div className="inline-flex items-center gap-1">
                          <Button
                            variant="ghost"
                            onClick={() => openOperationModal('STOCK_IN', item.id)}
                          >
                            + In
                          </Button>
                          <Button
                            variant="ghost"
                            onClick={() => openOperationModal('STOCK_OUT', item.id)}
                          >
                            - Out
                          </Button>
                          {canAdjust && (
                            <Button
                              variant="ghost"
                              onClick={() => openOperationModal('ADJUSTMENT', item.id)}
                            >
                              Adjust
                            </Button>
                          )}
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <PaginationBar
              page={overview.products.page}
              totalPages={overview.products.totalPages}
              totalElements={overview.products.totalElements}
              size={overview.products.size}
              onPageChange={setStockPage}
            />
          </>
        )}
      </Card>

      <Card>
        <CardHeader className="flex flex-col gap-3 lg:flex-row lg:items-center lg:justify-between">
          <div>
            <h3 className="text-base font-semibold text-slate-900">
              Inventory Transaction History
            </h3>
            <p className="text-xs text-slate-500">
              Immutable audit log of every stock in, stock out, and adjustment event.
            </p>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            <select
              value={txProductId}
              onChange={(e) => {
                setTxPage(0);
                setTxProductId(e.target.value);
              }}
              aria-label="Filter history by product"
              className="rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm text-slate-700 focus:border-brand-500 focus:outline-none"
            >
              <option value="">All products</option>
              {activeProducts.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.name} ({p.sku})
                </option>
              ))}
            </select>

            <select
              value={txType}
              onChange={(e) => {
                setTxPage(0);
                setTxType(e.target.value as InventoryTransactionType | '');
              }}
              aria-label="Filter history by transaction type"
              className="rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm text-slate-700 focus:border-brand-500 focus:outline-none"
            >
              <option value="">All types</option>
              <option value="STOCK_IN">Stock In</option>
              <option value="STOCK_OUT">Stock Out</option>
              <option value="ADJUSTMENT">Adjustment</option>
              <option value="INITIAL">Initial</option>
            </select>

            <input
              type="date"
              value={txFrom}
              onChange={(e) => {
                setTxPage(0);
                setTxFrom(e.target.value);
              }}
              aria-label="Filter transactions from date"
              className="rounded-lg border border-slate-300 px-2.5 py-1.5 text-sm text-slate-700 focus:border-brand-500 focus:outline-none"
            />
            <input
              type="date"
              value={txTo}
              onChange={(e) => {
                setTxPage(0);
                setTxTo(e.target.value);
              }}
              aria-label="Filter transactions to date"
              className="rounded-lg border border-slate-300 px-2.5 py-1.5 text-sm text-slate-700 focus:border-brand-500 focus:outline-none"
            />
          </div>
        </CardHeader>

        {isLoadingTx ? (
          <CardBody className="py-10 text-center text-sm text-slate-500">
            Loading transaction ledger...
          </CardBody>
        ) : !txPageData || txPageData.content.length === 0 ? (
          <div className="p-4">
            <EmptyState
              icon={<Boxes className="h-6 w-6" />}
              title="No stock movements recorded"
              description="Stock-in, stock-out, and adjustment movements will appear here with user attribution."
            />
          </div>
        ) : (
          <>
            <div className="overflow-x-auto">
              <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
                <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wider text-slate-500">
                  <tr>
                    <th className="px-4 py-3">Timestamp</th>
                    <th className="px-4 py-3">Product</th>
                    <th className="px-4 py-3">Type</th>
                    <th className="px-4 py-3 text-right">Change</th>
                    <th className="px-4 py-3 text-right">Stock Flow</th>
                    <th className="px-4 py-3">Reason</th>
                    <th className="px-4 py-3">Recorded By</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-200 bg-white">
                  {txPageData.content.map((tx) => (
                    <tr key={tx.id} className="hover:bg-slate-50/70">
                      <td className="px-4 py-3 text-xs text-slate-500">
                        {formatDateTime(tx.createdAt)}
                      </td>
                      <td className="px-4 py-3">
                        <div className="font-medium text-slate-900">{tx.productName}</div>
                        <div className="font-mono text-xs text-slate-500">{tx.productSku}</div>
                      </td>
                      <td className="px-4 py-3">
                        <Badge tone={TX_BADGE_TONE[tx.transactionType]}>
                          {tx.transactionType}
                        </Badge>
                      </td>
                      <td className="px-4 py-3 text-right font-semibold">
                        <span
                          className={
                            tx.quantityDelta > 0
                              ? 'text-emerald-700'
                              : tx.quantityDelta < 0
                                ? 'text-rose-700'
                                : 'text-slate-700'
                          }
                        >
                          {tx.quantityDelta > 0 ? `+${tx.quantityDelta}` : tx.quantityDelta}
                        </span>
                      </td>
                      <td className="px-4 py-3 text-right text-xs text-slate-600">
                        {tx.previousQuantity} →{' '}
                        <span className="font-semibold text-slate-900">{tx.newQuantity}</span>
                      </td>
                      <td className="px-4 py-3 text-slate-700">{tx.reason}</td>
                      <td className="px-4 py-3 text-xs text-slate-600">
                        {tx.createdByName || 'System'}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <PaginationBar
              page={txPageData.page}
              totalPages={txPageData.totalPages}
              totalElements={txPageData.totalElements}
              size={txPageData.size}
              onPageChange={setTxPage}
            />
          </>
        )}
      </Card>

      <InventoryOperationModal
        mode={opMode}
        products={activeProducts}
        preselectedProductId={opProductId}
        onClose={() => setOpMode(null)}
        onCompleted={refreshAll}
      />
    </div>
  );
}
