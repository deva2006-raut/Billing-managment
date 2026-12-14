import {
  CheckCircle2,
  Download,
  Minus,
  Plus,
  Search,
  ShoppingCart,
  Trash2,
  UserPlus,
} from 'lucide-react';
import { useCallback, useEffect, useMemo, useState, type FormEvent } from 'react';
import { CustomerFormModal } from '../components/customers/CustomerFormModal';
import { InvoiceDetailModal } from '../components/invoices/InvoiceDetailModal';
import { Badge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { Card, CardBody, CardHeader } from '../components/ui/Card';
import { EmptyState } from '../components/ui/EmptyState';
import { PageHeader } from '../components/ui/PageHeader';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { extractErrorMessage, formatCurrency } from '../lib/formatters';
import {
  downloadInvoicePdf,
  listPosProducts,
  posCheckout,
  type InvoiceDto,
  type PaymentMethod,
} from '../services/billingService';
import { listCategories, type CategoryDto } from '../services/categoryService';
import { listCustomers, type CustomerDto } from '../services/customerService';
import type { ProductDto } from '../services/productService';

interface CartItem {
  product: ProductDto;
  quantity: number;
  discountAmount: number;
}

type PaymentMode = 'FULL' | 'PARTIAL' | 'UNPAID';

function createIdempotencyKey(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return `pos-${crypto.randomUUID()}`;
  }
  return `pos-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
}

export function PosPage() {
  const { user } = useAuth();
  const { showToast } = useToast();
  const canDiscount = user?.activeRole === 'OWNER' || user?.activeRole === 'ADMIN';
  const activeBusiness = user?.memberships.find(
    (m) => m.businessId === user.activeBusinessId,
  );
  const currencyCode = activeBusiness?.currencyCode ?? 'USD';

  const [searchInput, setSearchInput] = useState('');
  const [appliedSearch, setAppliedSearch] = useState('');
  const [categoryId, setCategoryId] = useState('');
  const [products, setProducts] = useState<ProductDto[]>([]);
  const [categories, setCategories] = useState<CategoryDto[]>([]);
  const [customers, setCustomers] = useState<CustomerDto[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);

  const [cart, setCart] = useState<CartItem[]>([]);
  const [selectedCustomerId, setSelectedCustomerId] = useState('');
  const [invoiceDiscount, setInvoiceDiscount] = useState('0');
  const [supplyStateCode, setSupplyStateCode] = useState('');
  const [notes, setNotes] = useState('');

  const [paymentMode, setPaymentMode] = useState<PaymentMode>('FULL');
  const [paymentMethod, setPaymentMethod] = useState<PaymentMethod>('CASH');
  const [partialAmount, setPartialAmount] = useState('');
  const [paymentRef, setPaymentRef] = useState('');

  const [idempotencyKey, setIdempotencyKey] = useState<string>(() => createIdempotencyKey());
  const [checkoutError, setCheckoutError] = useState<string | null>(null);
  const [isCheckingOut, setIsCheckingOut] = useState(false);

  const [completedInvoice, setCompletedInvoice] = useState<InvoiceDto | null>(null);
  const [viewInvoiceModal, setViewInvoiceModal] = useState<InvoiceDto | null>(null);
  const [customerModalOpen, setCustomerModalOpen] = useState(false);

  const loadPosCatalog = useCallback(async () => {
    setIsLoading(true);
    setLoadError(null);
    try {
      const [prodRes, catRes, custRes] = await Promise.all([
        listPosProducts({
          search: appliedSearch || undefined,
          categoryId: categoryId || undefined,
          size: 50,
        }),
        listCategories({ active: true, size: 100 }),
        listCustomers({ active: true, size: 100 }),
      ]);
      setProducts(prodRes.content);
      setCategories(catRes.content);
      setCustomers(custRes.content);
    } catch (err) {
      setLoadError(extractErrorMessage(err, 'Failed to load POS catalog.'));
    } finally {
      setIsLoading(false);
    }
  }, [appliedSearch, categoryId]);

  useEffect(() => {
    void loadPosCatalog();
  }, [loadPosCatalog]);

  const handleSearchSubmit = (event: FormEvent) => {
    event.preventDefault();
    setAppliedSearch(searchInput.trim());
  };

  const addToCart = (product: ProductDto) => {
    if (product.stockQuantity <= 0) {
      showToast({
        tone: 'error',
        title: 'Out of stock',
        description: `"${product.name}" has 0 units available.`,
      });
      return;
    }

    setCart((prev) => {
      const existing = prev.find((item) => item.product.id === product.id);
      if (existing) {
        if (existing.quantity >= product.stockQuantity) {
          showToast({
            tone: 'error',
            title: 'Stock limit reached',
            description: `Only ${product.stockQuantity} ${product.unit} available for "${product.name}".`,
          });
          return prev;
        }
        return prev.map((item) =>
          item.product.id === product.id
            ? { ...item, quantity: item.quantity + 1 }
            : item,
        );
      }
      return [...prev, { product, quantity: 1, discountAmount: 0 }];
    });
    setCompletedInvoice(null);
    setCheckoutError(null);
  };

  const updateCartQuantity = (productId: string, nextQuantity: number) => {
    setCart((prev) =>
      prev
        .map((item) => {
          if (item.product.id !== productId) {
            return item;
          }
          if (nextQuantity > item.product.stockQuantity) {
            showToast({
              tone: 'error',
              title: 'Insufficient stock',
              description: `Available stock is ${item.product.stockQuantity}.`,
            });
            return item;
          }
          return { ...item, quantity: nextQuantity };
        })
        .filter((item) => item.quantity > 0),
    );
  };

  const updateLineDiscount = (productId: string, discountValue: number) => {
    setCart((prev) =>
      prev.map((item) =>
        item.product.id === productId
          ? { ...item, discountAmount: Math.max(0, discountValue) }
          : item,
      ),
    );
  };

  const removeFromCart = (productId: string) => {
    setCart((prev) => prev.filter((item) => item.product.id !== productId));
  };

  const round2 = (n: number) => Math.round((n + 1e-9) * 100) / 100;

  const previewTotals = useMemo(() => {
    let grossSubtotal = 0;
    let totalLineDiscounts = 0;
    let totalTaxable = 0;
    let totalTax = 0;
    let grandTotal = 0;

    const invDiscount = canDiscount ? Math.max(0, Number(invoiceDiscount) || 0) : 0;
    const netLines = cart.map((item) => {
      const gross = round2(item.product.sellingPrice * item.quantity);
      const lineDisc = canDiscount ? Math.min(gross, round2(item.discountAmount)) : 0;
      grossSubtotal = round2(grossSubtotal + gross);
      totalLineDiscounts = round2(totalLineDiscounts + lineDisc);
      return { item, net: Math.max(0, round2(gross - lineDisc)) };
    });

    const netSum = round2(netLines.reduce((acc, l) => acc + l.net, 0));
    const boundedInvDiscount = Math.min(netSum, round2(invDiscount));

    let remainingInvDisc = boundedInvDiscount;
    for (let i = 0; i < netLines.length; i++) {
      const entry = netLines[i];
      let share = netSum > 0 ? round2((boundedInvDiscount * entry.net) / netSum) : 0;
      share = Math.min(share, entry.net, remainingInvDisc);
      if (i === netLines.length - 1) {
        share = Math.min(entry.net, remainingInvDisc);
      }
      remainingInvDisc = Math.max(0, round2(remainingInvDisc - share));

      const discounted = Math.max(0, round2(entry.net - share));
      const rate = entry.item.product.taxRatePercent ?? 0;
      const inclusive = Boolean(entry.item.product.taxInclusive);

      if (rate > 0) {
        if (inclusive) {
          const taxable = round2(discounted / (1 + rate / 100));
          const tax = round2(discounted - taxable);
          totalTaxable = round2(totalTaxable + taxable);
          totalTax = round2(totalTax + tax);
          grandTotal = round2(grandTotal + discounted);
        } else {
          const tax = round2((discounted * rate) / 100);
          totalTaxable = round2(totalTaxable + discounted);
          totalTax = round2(totalTax + tax);
          grandTotal = round2(grandTotal + discounted + tax);
        }
      } else {
        totalTaxable = round2(totalTaxable + discounted);
        grandTotal = round2(grandTotal + discounted);
      }
    }

    return {
      grossSubtotal,
      discount: round2(totalLineDiscounts + boundedInvDiscount),
      taxable: totalTaxable,
      tax: totalTax,
      grandTotal,
    };
  }, [cart, invoiceDiscount, canDiscount]);

  const handleCheckout = async (event: FormEvent) => {
    event.preventDefault();
    if (cart.length === 0) {
      setCheckoutError('Add at least one product to the cart before checkout.');
      return;
    }

    let initialPayment:
      | { amount: number; paymentMethod: PaymentMethod; referenceCode?: string }
      | undefined;

    if (paymentMode === 'FULL') {
      if (previewTotals.grandTotal > 0) {
        initialPayment = {
          amount: previewTotals.grandTotal,
          paymentMethod,
          referenceCode: paymentRef.trim() || undefined,
        };
      }
    } else if (paymentMode === 'PARTIAL') {
      const parsedPartial = Number(partialAmount);
      if (Number.isNaN(parsedPartial) || parsedPartial <= 0) {
        setCheckoutError('Partial payment amount must be greater than zero.');
        return;
      }
      if (parsedPartial > previewTotals.grandTotal) {
        setCheckoutError('Partial payment cannot exceed estimated payable total.');
        return;
      }
      initialPayment = {
        amount: parsedPartial,
        paymentMethod,
        referenceCode: paymentRef.trim() || undefined,
      };
    }

    setIsCheckingOut(true);
    setCheckoutError(null);
    try {
      const created = await posCheckout({
        customerId: selectedCustomerId || null,
        items: cart.map((item) => {
          const gross = round2(item.product.sellingPrice * item.quantity);
          return {
            productId: item.product.id,
            quantity: item.quantity,
            discountAmount: canDiscount ? Math.min(gross, Math.max(0, round2(item.discountAmount))) : 0,
          };
        }),
        discountAmount: canDiscount ? Math.max(0, Number(invoiceDiscount) || 0) : 0,
        supplyStateCode: supplyStateCode.trim().toUpperCase() || undefined,
        idempotencyKey,
        notes: notes.trim() || undefined,
        initialPayment,
      });

      setCompletedInvoice(created);
      setCart([]);
      setInvoiceDiscount('0');
      setNotes('');
      setPartialAmount('');
      setPaymentRef('');
      setIdempotencyKey(createIdempotencyKey());

      showToast({
        tone: 'success',
        title: 'Checkout complete',
        description: `Invoice ${created.invoiceNumber} issued (${formatCurrency(created.totalAmount, created.currencyCode)}).`,
      });
      await loadPosCatalog();
    } catch (err) {
      setCheckoutError(extractErrorMessage(err, 'Checkout failed. No stock was deducted.'));
    } finally {
      setIsCheckingOut(false);
    }
  };

  return (
    <div>
      <PageHeader
        title="Point of Sale (POS)"
        subtitle="Build customer carts, calculate GST accurately, and issue transactional invoices."
      />

      {completedInvoice && (
        <Card className="mb-6 border-emerald-200 bg-emerald-50/70">
          <CardBody className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
            <div className="flex items-start gap-3">
              <CheckCircle2 className="mt-0.5 h-6 w-6 shrink-0 text-emerald-600" />
              <div>
                <div className="flex items-center gap-2">
                  <h3 className="text-base font-semibold text-emerald-950">
                    Checkout Successful — {completedInvoice.invoiceNumber}
                  </h3>
                  <Badge tone="success">{completedInvoice.status}</Badge>
                </div>
                <p className="mt-1 text-xs text-emerald-800">
                  Total: {formatCurrency(completedInvoice.totalAmount, completedInvoice.currencyCode)} •{' '}
                  Paid: {formatCurrency(completedInvoice.paidAmount, completedInvoice.currencyCode)} •{' '}
                  Balance: {formatCurrency(completedInvoice.balanceDue, completedInvoice.currencyCode)}
                </p>
              </div>
            </div>
            <div className="flex flex-wrap gap-2">
              <Button
                variant="secondary"
                onClick={() => {
                  void (async () => {
                    try {
                      await downloadInvoicePdf(completedInvoice.id, completedInvoice.invoiceNumber);
                    } catch (err) {
                      showToast({
                        tone: 'error',
                        title: 'PDF download failed',
                        description: extractErrorMessage(err, 'Unable to download invoice PDF.'),
                      });
                    }
                  })();
                }}
              >
                <Download className="h-4 w-4" aria-hidden="true" />
                Download PDF
              </Button>
              <Button onClick={() => setViewInvoiceModal(completedInvoice)}>
                View Invoice
              </Button>
            </div>
          </CardBody>
        </Card>
      )}

      <div className="grid gap-6 lg:grid-cols-12">
        <div className="lg:col-span-7">
          <Card className="mb-4">
            <CardBody>
              <form onSubmit={handleSearchSubmit} className="flex flex-col gap-3 sm:flex-row">
                <div className="relative flex-1">
                  <Search
                    className="pointer-events-none absolute top-2.5 left-3 h-4 w-4 text-slate-400"
                    aria-hidden="true"
                  />
                  <input
                    type="search"
                    value={searchInput}
                    onChange={(e) => setSearchInput(e.target.value)}
                    placeholder="Scan barcode or search product name / SKU..."
                    aria-label="Search POS products"
                    className="w-full rounded-lg border border-slate-300 py-2 pr-3 pl-9 text-sm text-slate-900 focus:border-brand-500 focus:outline-none"
                  />
                </div>
                <select
                  value={categoryId}
                  onChange={(e) => setCategoryId(e.target.value)}
                  aria-label="Filter POS products by category"
                  className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700 focus:border-brand-500 focus:outline-none"
                >
                  <option value="">All categories</option>
                  {categories.map((cat) => (
                    <option key={cat.id} value={cat.id}>
                      {cat.name}
                    </option>
                  ))}
                </select>
                <Button type="submit" variant="secondary">
                  Search
                </Button>
              </form>
            </CardBody>
          </Card>

          {loadError && (
            <div
              role="alert"
              className="mb-4 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800"
            >
              {loadError}
            </div>
          )}

          {isLoading ? (
            <Card>
              <CardBody className="py-12 text-center text-sm text-slate-500">
                Loading sellable catalog...
              </CardBody>
            </Card>
          ) : products.length === 0 ? (
            <EmptyState
              icon={<ShoppingCart className="h-6 w-6" />}
              title="No active products available"
              description="Add active products with inventory before starting POS billing."
            />
          ) : (
            <div className="grid gap-3 sm:grid-cols-2">
              {products.map((product) => {
                const inCartQty =
                  cart.find((c) => c.product.id === product.id)?.quantity ?? 0;
                const remaining = product.stockQuantity - inCartQty;
                return (
                  <Card key={product.id} className="transition-shadow hover:shadow-md">
                    <CardBody className="flex h-full flex-col justify-between gap-3">
                      <div>
                        <div className="flex items-start justify-between gap-2">
                          <h3 className="font-semibold text-slate-900">{product.name}</h3>
                          <Badge tone={remaining <= 0 ? 'danger' : product.lowStock ? 'warning' : 'success'}>
                            Stock: {product.stockQuantity}
                          </Badge>
                        </div>
                        <p className="mt-1 font-mono text-xs text-slate-500">
                          {product.sku}
                          {product.barcode ? ` • ${product.barcode}` : ''}
                        </p>
                      </div>

                      <div className="flex items-center justify-between border-t border-slate-100 pt-3">
                        <div>
                          <div className="text-base font-bold text-slate-900">
                            {formatCurrency(product.sellingPrice, currencyCode)}
                          </div>
                          <div className="text-[11px] text-slate-500">
                            GST {product.taxRatePercent ?? 0}% ({product.taxInclusive ? 'Incl.' : 'Excl.'})
                          </div>
                        </div>
                        <Button
                          onClick={() => addToCart(product)}
                          disabled={remaining <= 0}
                          aria-label={`Add ${product.name} to cart`}
                        >
                          <Plus className="h-4 w-4" aria-hidden="true" />
                          Add
                        </Button>
                      </div>
                    </CardBody>
                  </Card>
                );
              })}
            </div>
          )}
        </div>

        <div className="lg:col-span-5">
          <Card>
            <CardHeader className="flex items-center justify-between">
              <div>
                <h3 className="text-base font-semibold text-slate-900">Checkout Cart</h3>
                <p className="text-xs text-slate-500">
                  Server recalculates final taxes and locks stock on submit.
                </p>
              </div>
              <Badge tone="brand">{cart.reduce((s, i) => s + i.quantity, 0)} items</Badge>
            </CardHeader>

            <CardBody>
              <form onSubmit={handleCheckout} className="space-y-4" noValidate>
                {checkoutError && (
                  <div
                    role="alert"
                    className="rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700"
                  >
                    {checkoutError}
                  </div>
                )}

                <div>
                  <div className="mb-1 flex items-center justify-between">
                    <label
                      htmlFor="pos-customer"
                      className="text-xs font-semibold uppercase tracking-wide text-slate-600"
                    >
                      Customer
                    </label>
                    <button
                      type="button"
                      onClick={() => setCustomerModalOpen(true)}
                      className="inline-flex items-center gap-1 text-xs font-medium text-brand-600 hover:text-brand-700"
                    >
                      <UserPlus className="h-3.5 w-3.5" aria-hidden="true" />
                      Quick Add
                    </button>
                  </div>
                  <select
                    id="pos-customer"
                    value={selectedCustomerId}
                    onChange={(e) => setSelectedCustomerId(e.target.value)}
                    className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-brand-500 focus:outline-none"
                  >
                    <option value="">Walk-in Customer</option>
                    {customers.map((c) => (
                      <option key={c.id} value={c.id}>
                        {c.name} {c.phone ? `(${c.phone})` : ''}
                      </option>
                    ))}
                  </select>
                </div>

                {cart.length === 0 ? (
                  <div className="rounded-lg border border-dashed border-slate-300 py-8 text-center text-xs text-slate-500">
                    Cart is empty. Select products on the left to add items.
                  </div>
                ) : (
                  <div className="divide-y divide-slate-200 rounded-lg border border-slate-200">
                    {cart.map((item) => (
                      <div key={item.product.id} className="space-y-2 p-3 text-xs">
                        <div className="flex items-start justify-between gap-2">
                          <div>
                            <p className="text-sm font-medium text-slate-900">
                              {item.product.name}
                            </p>
                            <p className="text-slate-500">
                              {formatCurrency(item.product.sellingPrice, currencyCode)} ×{' '}
                              {item.quantity} (GST {item.product.taxRatePercent ?? 0}%)
                            </p>
                          </div>
                          <button
                            type="button"
                            onClick={() => removeFromCart(item.product.id)}
                            className="rounded p-1 text-rose-500 hover:bg-rose-50"
                            aria-label={`Remove ${item.product.name}`}
                          >
                            <Trash2 className="h-4 w-4" />
                          </button>
                        </div>

                        <div className="flex items-center justify-between gap-2">
                          <div className="inline-flex items-center rounded-lg border border-slate-300">
                            <button
                              type="button"
                              onClick={() =>
                                updateCartQuantity(item.product.id, item.quantity - 1)
                              }
                              className="px-2 py-1 text-slate-700 hover:bg-slate-100"
                              aria-label={`Decrease quantity for ${item.product.name}`}
                            >
                              <Minus className="h-3.5 w-3.5" />
                            </button>
                            <span className="px-3 text-xs font-semibold text-slate-900">
                              {item.quantity}
                            </span>
                            <button
                              type="button"
                              onClick={() =>
                                updateCartQuantity(item.product.id, item.quantity + 1)
                              }
                              disabled={item.quantity >= item.product.stockQuantity}
                              className="px-2 py-1 text-slate-700 hover:bg-slate-100 disabled:opacity-40"
                              aria-label={`Increase quantity for ${item.product.name}`}
                            >
                              <Plus className="h-3.5 w-3.5" />
                            </button>
                          </div>

                          {canDiscount && (
                            <div className="flex items-center gap-1.5">
                              <span className="text-slate-500">Disc:</span>
                              <input
                                type="number"
                                min="0"
                                step="0.01"
                                value={item.discountAmount}
                                onChange={(e) =>
                                  updateLineDiscount(
                                    item.product.id,
                                    Number(e.target.value) || 0,
                                  )
                                }
                                aria-label={`Line discount for ${item.product.name}`}
                                className="w-20 rounded border border-slate-300 px-2 py-1 text-right text-xs"
                              />
                            </div>
                          )}
                        </div>
                      </div>
                    ))}
                  </div>
                )}

                <div className="grid gap-3 sm:grid-cols-2">
                  <div>
                    <label
                      htmlFor="pos-supply-state"
                      className="mb-1 block text-xs font-semibold uppercase tracking-wide text-slate-600"
                    >
                      Supply State (Optional)
                    </label>
                    <input
                      id="pos-supply-state"
                      type="text"
                      value={supplyStateCode}
                      onChange={(e) => setSupplyStateCode(e.target.value.toUpperCase())}
                      placeholder="e.g. MH or DL"
                      className="w-full rounded-lg border border-slate-300 px-3 py-1.5 text-sm uppercase"
                    />
                  </div>
                  {canDiscount ? (
                    <div>
                      <label
                        htmlFor="pos-invoice-discount"
                        className="mb-1 block text-xs font-semibold uppercase tracking-wide text-slate-600"
                      >
                        Invoice Discount
                      </label>
                      <input
                        id="pos-invoice-discount"
                        type="number"
                        step="0.01"
                        min="0"
                        value={invoiceDiscount}
                        onChange={(e) => setInvoiceDiscount(e.target.value)}
                        className="w-full rounded-lg border border-slate-300 px-3 py-1.5 text-sm"
                      />
                    </div>
                  ) : (
                    <div className="flex items-end pb-1 text-xs text-slate-500">
                      Discounts restricted to OWNER / ADMIN.
                    </div>
                  )}
                </div>

                <div className="space-y-2 rounded-lg border border-slate-200 bg-slate-50 p-3 text-xs">
                  <div className="flex justify-between">
                    <span className="text-slate-600">Subtotal (Est.)</span>
                    <span className="font-medium text-slate-900">
                      {formatCurrency(previewTotals.grossSubtotal, currencyCode)}
                    </span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-600">Discount</span>
                    <span className="font-medium text-slate-900">
                      -{formatCurrency(previewTotals.discount, currencyCode)}
                    </span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-600">Taxable Value</span>
                    <span className="font-medium text-slate-900">
                      {formatCurrency(previewTotals.taxable, currencyCode)}
                    </span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-600">Estimated GST</span>
                    <span className="font-medium text-slate-900">
                      {formatCurrency(previewTotals.tax, currencyCode)}
                    </span>
                  </div>
                  <div className="flex justify-between border-t border-slate-200 pt-2 text-sm font-bold text-slate-900">
                    <span>Payable Total</span>
                    <span>{formatCurrency(previewTotals.grandTotal, currencyCode)}</span>
                  </div>
                </div>

                <div className="space-y-3 rounded-lg border border-slate-200 p-3">
                  <p className="text-xs font-semibold uppercase tracking-wide text-slate-600">
                    Payment at Checkout
                  </p>
                  <div className="grid grid-cols-3 gap-2">
                    {(['FULL', 'PARTIAL', 'UNPAID'] as PaymentMode[]).map((mode) => (
                      <button
                        key={mode}
                        type="button"
                        onClick={() => setPaymentMode(mode)}
                        className={`rounded-lg border px-2 py-1.5 text-xs font-medium ${
                          paymentMode === mode
                            ? 'border-brand-600 bg-brand-50 text-brand-700'
                            : 'border-slate-300 bg-white text-slate-700 hover:bg-slate-50'
                        }`}
                      >
                        {mode === 'FULL'
                          ? 'Full Pay'
                          : mode === 'PARTIAL'
                            ? 'Partial Pay'
                            : 'Unpaid Credit'}
                      </button>
                    ))}
                  </div>

                  {paymentMode !== 'UNPAID' && (
                    <div className="grid gap-2 sm:grid-cols-2">
                      <select
                        value={paymentMethod}
                        onChange={(e) => setPaymentMethod(e.target.value as PaymentMethod)}
                        aria-label="Checkout payment method"
                        className="rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm"
                      >
                        <option value="CASH">Cash</option>
                        <option value="UPI">UPI</option>
                        <option value="CARD">Card</option>
                        <option value="BANK_TRANSFER">Bank Transfer</option>
                      </select>

                      {paymentMode === 'PARTIAL' && (
                        <input
                          type="number"
                          step="0.01"
                          min="0.01"
                          value={partialAmount}
                          onChange={(e) => setPartialAmount(e.target.value)}
                          placeholder="Partial amount"
                          aria-label="Partial payment amount"
                          className="rounded-lg border border-slate-300 px-3 py-1.5 text-sm"
                        />
                      )}
                      <input
                        type="text"
                        value={paymentRef}
                        onChange={(e) => setPaymentRef(e.target.value)}
                        placeholder="Ref # (optional)"
                        aria-label="Payment reference"
                        className={`rounded-lg border border-slate-300 px-3 py-1.5 text-sm ${
                          paymentMode === 'PARTIAL' ? 'sm:col-span-2' : ''
                        }`}
                      />
                    </div>
                  )}

                  <input
                    type="text"
                    value={notes}
                    onChange={(e) => setNotes(e.target.value)}
                    placeholder="Invoice notes (optional)"
                    aria-label="Invoice notes"
                    className="w-full rounded-lg border border-slate-300 px-3 py-1.5 text-sm"
                  />
                </div>

                <Button
                  type="submit"
                  className="w-full py-2.5"
                  disabled={isCheckingOut || cart.length === 0}
                >
                  {isCheckingOut
                    ? 'Processing Checkout...'
                    : `Complete Checkout (${formatCurrency(previewTotals.grandTotal, currencyCode)})`}
                </Button>
              </form>
            </CardBody>
          </Card>
        </div>
      </div>

      <CustomerFormModal
        open={customerModalOpen}
        customer={null}
        onClose={() => setCustomerModalOpen(false)}
        onSaved={async (saved) => {
          await loadPosCatalog();
          setSelectedCustomerId(saved.id);
        }}
      />

      <InvoiceDetailModal
        invoice={viewInvoiceModal}
        onClose={() => setViewInvoiceModal(null)}
        onUpdated={async (updated) => {
          setViewInvoiceModal(updated);
          if (completedInvoice?.id === updated.id) {
            setCompletedInvoice(updated);
          }
          await loadPosCatalog();
        }}
      />
    </div>
  );
}
