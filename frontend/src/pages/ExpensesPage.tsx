import { Ban, Edit2, Eye, Plus, Receipt, Search, X } from 'lucide-react';
import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { Badge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { Card, CardBody, CardHeader } from '../components/ui/Card';
import { EmptyState } from '../components/ui/EmptyState';
import { PageHeader } from '../components/ui/PageHeader';
import { PaginationBar } from '../components/ui/PaginationBar';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { extractErrorMessage, formatCurrency, formatDateTime } from '../lib/formatters';
import type { PageResponse } from '../services/categoryService';
import {
  cancelExpense,
  createExpense,
  listExpenses,
  updateExpense,
  type ExpenseDto,
  type ExpenseStatus,
} from '../services/expenseService';

interface ExpensesPageProps {
  embedded?: boolean;
  onExpenseMutated?: () => Promise<void> | void;
}

export function ExpensesPage({ embedded = false, onExpenseMutated }: ExpensesPageProps) {
  const { user, isInitializing } = useAuth();
  const { showToast } = useToast();
  const canManage = user?.activeRole === 'OWNER' || user?.activeRole === 'ADMIN';
  const activeBusiness = user?.memberships.find((m) => m.businessId === user.activeBusinessId);
  const currencyCode = activeBusiness?.currencyCode ?? 'USD';

  const [searchInput, setSearchInput] = useState('');
  const [appliedSearch, setAppliedSearch] = useState('');
  const [categoryFilter, setCategoryFilter] = useState('');
  const [statusFilter, setStatusFilter] = useState<ExpenseStatus | ''>('');
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');
  const [page, setPage] = useState(0);

  const [pageData, setPageData] = useState<PageResponse<ExpenseDto> | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);

  const [formOpen, setFormOpen] = useState(false);
  const [editingExpense, setEditingExpense] = useState<ExpenseDto | null>(null);
  const [categoryInput, setCategoryInput] = useState('');
  const [titleInput, setTitleInput] = useState('');
  const [amountInput, setAmountInput] = useState('');
  const [incurredOnInput, setIncurredOnInput] = useState(() => new Date().toISOString().slice(0, 10));
  const [notesInput, setNotesInput] = useState('');
  const [formError, setFormError] = useState<string | null>(null);
  const [isSaving, setIsSaving] = useState(false);

  const [detailExpense, setDetailExpense] = useState<ExpenseDto | null>(null);

  const [cancelTarget, setCancelTarget] = useState<ExpenseDto | null>(null);
  const [cancelReason, setCancelReason] = useState('');
  const [cancelError, setCancelError] = useState<string | null>(null);
  const [isCancelling, setIsCancelling] = useState(false);

  const loadExpenses = useCallback(async () => {
    if (isInitializing || !user) {
      return;
    }
    setIsLoading(true);
    setLoadError(null);
    try {
      const data = await listExpenses({
        search: appliedSearch || undefined,
        category: categoryFilter.trim() || undefined,
        status: statusFilter,
        from: fromDate || undefined,
        to: toDate || undefined,
        page,
        size: 10,
      });
      setPageData(data);
    } catch (err) {
      setLoadError(extractErrorMessage(err, 'Failed to load expenses.'));
    } finally {
      setIsLoading(false);
    }
  }, [appliedSearch, categoryFilter, statusFilter, fromDate, toDate, page, isInitializing, user]);

  useEffect(() => {
    void loadExpenses();
  }, [loadExpenses]);

  const handleSearchSubmit = (event: FormEvent) => {
    event.preventDefault();
    setPage(0);
    setAppliedSearch(searchInput.trim());
  };

  const openCreateModal = () => {
    setEditingExpense(null);
    setCategoryInput('');
    setTitleInput('');
    setAmountInput('');
    setIncurredOnInput(new Date().toISOString().slice(0, 10));
    setNotesInput('');
    setFormError(null);
    setFormOpen(true);
  };

  const openEditModal = (expense: ExpenseDto) => {
    if (expense.status === 'CANCELLED') {
      return;
    }
    setEditingExpense(expense);
    setCategoryInput(expense.category);
    setTitleInput(expense.title);
    setAmountInput(String(expense.amount));
    setIncurredOnInput(expense.incurredOn);
    setNotesInput(expense.notes ?? '');
    setFormError(null);
    setFormOpen(true);
  };

  const handleFormSubmit = async (event: FormEvent) => {
    event.preventDefault();
    const trimmedCategory = categoryInput.trim();
    const trimmedTitle = titleInput.trim();
    const parsedAmount = Number(amountInput);

    if (trimmedCategory.length < 2 || trimmedCategory.length > 100) {
      setFormError('Category must be between 2 and 100 characters.');
      return;
    }
    if (trimmedTitle.length < 2 || trimmedTitle.length > 200) {
      setFormError('Expense title must be between 2 and 200 characters.');
      return;
    }
    if (Number.isNaN(parsedAmount) || parsedAmount <= 0) {
      setFormError('Amount must be greater than zero.');
      return;
    }
    if (!incurredOnInput) {
      setFormError('Incurred date is required.');
      return;
    }

    setIsSaving(true);
    setFormError(null);
    try {
      if (editingExpense) {
        await updateExpense(editingExpense.id, {
          category: trimmedCategory,
          title: trimmedTitle,
          amount: parsedAmount,
          incurredOn: incurredOnInput,
          notes: notesInput.trim() || undefined,
        });
        showToast({
          tone: 'success',
          title: 'Expense updated',
          description: `"${trimmedTitle}" updated.`,
        });
      } else {
        await createExpense({
          category: trimmedCategory,
          title: trimmedTitle,
          amount: parsedAmount,
          incurredOn: incurredOnInput,
          notes: notesInput.trim() || undefined,
        });
        showToast({
          tone: 'success',
          title: 'Expense recorded',
          description: `"${trimmedTitle}" added as ACTIVE.`,
        });
      }
      setFormOpen(false);
      await loadExpenses();
      if (onExpenseMutated) await onExpenseMutated();
    } catch (err) {
      setFormError(extractErrorMessage(err, 'Failed to save expense.'));
    } finally {
      setIsSaving(false);
    }
  };

  const handleCancelSubmit = async (event: FormEvent) => {
    event.preventDefault();
    if (!cancelTarget) return;
    const trimmed = cancelReason.trim();
    if (trimmed.length < 2) {
      setCancelError('Cancellation reason is required (at least 2 characters).');
      return;
    }

    setIsCancelling(true);
    setCancelError(null);
    try {
      await cancelExpense(cancelTarget.id, trimmed);
      showToast({
        tone: 'success',
        title: 'Expense cancelled',
        description: `"${cancelTarget.title}" marked CANCELLED and excluded from active totals.`,
      });
      setCancelTarget(null);
      setCancelReason('');
      await loadExpenses();
      if (onExpenseMutated) await onExpenseMutated();
    } catch (err) {
      setCancelError(extractErrorMessage(err, 'Failed to cancel expense.'));
    } finally {
      setIsCancelling(false);
    }
  };

  return (
    <div>
      {!embedded ? (
        <PageHeader
          title="Expense Management"
          subtitle="Record operational expenses with immutable audit trails and soft cancellation."
          actions={
            <Button onClick={openCreateModal}>
              <Plus className="h-4 w-4" aria-hidden="true" />
              Add Expense
            </Button>
          }
        />
      ) : (
        <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
          <div>
            <h3 className="text-base font-semibold text-slate-900">Expense Ledger (Auditable)</h3>
            <p className="text-xs text-slate-500">
              Cancelled expenses remain visible for audit and are excluded from active totals.
            </p>
          </div>
          <Button onClick={openCreateModal}>
            <Plus className="h-4 w-4" aria-hidden="true" />
            Add Expense
          </Button>
        </div>
      )}

      <Card className="mb-6">
        <CardBody>
          <form onSubmit={handleSearchSubmit} className="grid gap-3 lg:grid-cols-12">
            <div className="relative lg:col-span-4">
              <Search
                className="pointer-events-none absolute top-2.5 left-3 h-4 w-4 text-slate-400"
                aria-hidden="true"
              />
              <input
                type="search"
                value={searchInput}
                onChange={(e) => setSearchInput(e.target.value)}
                placeholder="Search title, category, notes..."
                aria-label="Search expenses"
                className="w-full rounded-lg border border-slate-300 py-2 pr-3 pl-9 text-sm text-slate-900"
              />
            </div>

            <div className="lg:col-span-2">
              <input
                type="text"
                value={categoryFilter}
                onChange={(e) => {
                  setPage(0);
                  setCategoryFilter(e.target.value);
                }}
                placeholder="Category"
                aria-label="Filter by expense category"
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900"
              />
            </div>

            <div className="lg:col-span-2">
              <select
                value={statusFilter}
                onChange={(e) => {
                  setPage(0);
                  setStatusFilter(e.target.value as ExpenseStatus | '');
                }}
                aria-label="Filter expenses by status"
                className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700"
              >
                <option value="">All statuses</option>
                <option value="ACTIVE">Active only</option>
                <option value="CANCELLED">Cancelled only</option>
              </select>
            </div>

            <div className="lg:col-span-3 flex items-center gap-2">
              <input
                type="date"
                value={fromDate}
                onChange={(e) => {
                  setPage(0);
                  setFromDate(e.target.value);
                }}
                aria-label="Expenses from date"
                className="w-full rounded-lg border border-slate-300 px-2 py-2 text-xs text-slate-700"
              />
              <input
                type="date"
                value={toDate}
                onChange={(e) => {
                  setPage(0);
                  setToDate(e.target.value);
                }}
                aria-label="Expenses to date"
                className="w-full rounded-lg border border-slate-300 px-2 py-2 text-xs text-slate-700"
              />
            </div>

            <div className="lg:col-span-1 flex justify-end">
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
          <Button variant="secondary" onClick={() => void loadExpenses()}>
            Retry
          </Button>
        </div>
      )}

      {isLoading ? (
        <Card>
          <CardBody className="py-12 text-center text-sm text-slate-500">
            Loading expenses...
          </CardBody>
        </Card>
      ) : !pageData || pageData.content.length === 0 ? (
        <EmptyState
          icon={<Receipt className="h-6 w-6" />}
          title="No expenses recorded"
          description="Record operational expenses such as rent, utilities, or supplies to track net profitability."
        />
      ) : (
        <Card>
          <CardHeader className="flex items-center justify-between">
            <h3 className="text-sm font-semibold text-slate-900">
              Expense Records ({pageData.totalElements})
            </h3>
            {!canManage && <Badge tone="neutral">Staff: Create & View Only</Badge>}
          </CardHeader>
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
              <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wider text-slate-500">
                <tr>
                  <th className="px-4 py-3">Date</th>
                  <th className="px-4 py-3">Title</th>
                  <th className="px-4 py-3">Category</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3 text-right">Amount</th>
                  <th className="px-4 py-3 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200 bg-white">
                {pageData.content.map((exp) => {
                  const isCancelled = exp.status === 'CANCELLED';
                  return (
                    <tr key={exp.id} className={isCancelled ? 'bg-slate-50/70 opacity-75' : 'hover:bg-slate-50/70'}>
                      <td className="px-4 py-3 text-xs text-slate-600">{exp.incurredOn}</td>
                      <td className="px-4 py-3">
                        <div className={`font-medium ${isCancelled ? 'line-through text-slate-500' : 'text-slate-900'}`}>
                          {exp.title}
                        </div>
                        {exp.cancellationReason && (
                          <div className="text-xs text-rose-600">
                            Cancelled: {exp.cancellationReason}
                          </div>
                        )}
                      </td>
                      <td className="px-4 py-3 text-slate-700">{exp.category}</td>
                      <td className="px-4 py-3">
                        <Badge tone={isCancelled ? 'danger' : 'success'}>{exp.status}</Badge>
                      </td>
                      <td className="px-4 py-3 text-right font-semibold text-slate-900">
                        {formatCurrency(exp.amount, currencyCode)}
                      </td>
                      <td className="px-4 py-3 text-right">
                        <div className="inline-flex items-center gap-1">
                          <Button
                            variant="ghost"
                            onClick={() => setDetailExpense(exp)}
                            aria-label={`View ${exp.title}`}
                          >
                            <Eye className="h-3.5 w-3.5" aria-hidden="true" />
                            View
                          </Button>
                          {canManage && !isCancelled && (
                            <>
                              <Button
                                variant="ghost"
                                onClick={() => openEditModal(exp)}
                                aria-label={`Edit ${exp.title}`}
                              >
                                <Edit2 className="h-3.5 w-3.5" aria-hidden="true" />
                                Edit
                              </Button>
                              <Button
                                variant="ghost"
                                onClick={() => {
                                  setCancelTarget(exp);
                                  setCancelReason('');
                                  setCancelError(null);
                                }}
                                className="text-rose-600 hover:bg-rose-50 hover:text-rose-700"
                                aria-label={`Cancel ${exp.title}`}
                              >
                                <Ban className="h-3.5 w-3.5" aria-hidden="true" />
                                Cancel
                              </Button>
                            </>
                          )}
                        </div>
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

      {formOpen && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/50 p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="expense-form-title"
        >
          <div className="w-full max-w-md rounded-xl border border-slate-200 bg-white p-6 shadow-xl">
            <div className="flex items-center justify-between border-b border-slate-100 pb-3">
              <h2 id="expense-form-title" className="text-base font-semibold text-slate-900">
                {editingExpense ? 'Edit Expense' : 'Record Expense'}
              </h2>
              <button
                type="button"
                onClick={() => setFormOpen(false)}
                className="rounded-md p-1 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
                aria-label="Close expense modal"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            <form onSubmit={handleFormSubmit} className="mt-4 space-y-4" noValidate>
              {formError && (
                <div role="alert" className="rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700">
                  {formError}
                </div>
              )}

              <div>
                <label htmlFor="exp-title" className="mb-1 block text-xs font-semibold uppercase text-slate-600">
                  Expense Title *
                </label>
                <input
                  id="exp-title"
                  type="text"
                  value={titleInput}
                  onChange={(e) => setTitleInput(e.target.value)}
                  placeholder="e.g. Monthly Store Rent"
                  className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
                />
              </div>

              <div className="grid gap-3 sm:grid-cols-2">
                <div>
                  <label htmlFor="exp-category" className="mb-1 block text-xs font-semibold uppercase text-slate-600">
                    Category *
                  </label>
                  <input
                    id="exp-category"
                    type="text"
                    value={categoryInput}
                    onChange={(e) => setCategoryInput(e.target.value)}
                    placeholder="e.g. Rent, Utilities"
                    className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
                  />
                </div>
                <div>
                  <label htmlFor="exp-amount" className="mb-1 block text-xs font-semibold uppercase text-slate-600">
                    Amount *
                  </label>
                  <input
                    id="exp-amount"
                    type="number"
                    step="0.01"
                    min="0.01"
                    value={amountInput}
                    onChange={(e) => setAmountInput(e.target.value)}
                    placeholder="0.00"
                    className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
                  />
                </div>
              </div>

              <div>
                <label htmlFor="exp-date" className="mb-1 block text-xs font-semibold uppercase text-slate-600">
                  Incurred Date *
                </label>
                <input
                  id="exp-date"
                  type="date"
                  value={incurredOnInput}
                  onChange={(e) => setIncurredOnInput(e.target.value)}
                  className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
                />
              </div>

              <div>
                <label htmlFor="exp-notes" className="mb-1 block text-xs font-semibold uppercase text-slate-600">
                  Notes
                </label>
                <textarea
                  id="exp-notes"
                  rows={2}
                  value={notesInput}
                  onChange={(e) => setNotesInput(e.target.value)}
                  placeholder="Optional receipt reference or details"
                  className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
                />
              </div>

              <div className="flex justify-end gap-2 pt-2">
                <Button variant="secondary" onClick={() => setFormOpen(false)} disabled={isSaving}>
                  Cancel
                </Button>
                <Button type="submit" disabled={isSaving}>
                  {isSaving ? 'Saving...' : editingExpense ? 'Save Changes' : 'Create Expense'}
                </Button>
              </div>
            </form>
          </div>
        </div>
      )}

      {detailExpense && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/50 p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="expense-detail-title"
        >
          <div className="w-full max-w-md rounded-xl border border-slate-200 bg-white p-6 shadow-xl">
            <div className="flex items-start justify-between border-b border-slate-100 pb-3">
              <div>
                <h2 id="expense-detail-title" className="text-base font-semibold text-slate-900">
                  {detailExpense.title}
                </h2>
                <p className="text-xs text-slate-500">{detailExpense.category}</p>
              </div>
              <button
                type="button"
                onClick={() => setDetailExpense(null)}
                className="rounded-md p-1 text-slate-400 hover:bg-slate-100"
                aria-label="Close expense details"
              >
                <X className="h-4 w-4" />
              </button>
            </div>
            <dl className="mt-4 space-y-2 text-sm">
              <div className="flex justify-between">
                <dt className="text-slate-500">Amount</dt>
                <dd className="font-semibold text-slate-900">
                  {formatCurrency(detailExpense.amount, currencyCode)}
                </dd>
              </div>
              <div className="flex justify-between">
                <dt className="text-slate-500">Status</dt>
                <dd>
                  <Badge tone={detailExpense.status === 'CANCELLED' ? 'danger' : 'success'}>
                    {detailExpense.status}
                  </Badge>
                </dd>
              </div>
              <div className="flex justify-between">
                <dt className="text-slate-500">Incurred On</dt>
                <dd className="text-slate-900">{detailExpense.incurredOn}</dd>
              </div>
              <div className="flex justify-between">
                <dt className="text-slate-500">Recorded By</dt>
                <dd className="text-slate-900">{detailExpense.recordedByName || 'User'}</dd>
              </div>
              {detailExpense.notes && (
                <div>
                  <dt className="text-xs text-slate-500">Notes</dt>
                  <dd className="mt-0.5 text-xs text-slate-700">{detailExpense.notes}</dd>
                </div>
              )}
              {detailExpense.status === 'CANCELLED' && (
                <div className="rounded-lg border border-rose-200 bg-rose-50 p-3 text-xs text-rose-800">
                  <p className="font-semibold">Cancelled Audit Info</p>
                  <p className="mt-0.5">Reason: {detailExpense.cancellationReason}</p>
                  <p>At: {formatDateTime(detailExpense.cancelledAt)}</p>
                </div>
              )}
            </dl>
            <div className="mt-5 flex justify-end">
              <Button variant="secondary" onClick={() => setDetailExpense(null)}>
                Close
              </Button>
            </div>
          </div>
        </div>
      )}

      {cancelTarget && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/50 p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="cancel-expense-title"
        >
          <div className="w-full max-w-md rounded-xl border border-slate-200 bg-white p-6 shadow-xl">
            <h2 id="cancel-expense-title" className="text-base font-semibold text-slate-900">
              Cancel Expense Record
            </h2>
            <p className="mt-1 text-xs text-slate-600">
              Soft-cancelling &quot;{cancelTarget.title}&quot; preserves the audit record while excluding it from active financial totals.
            </p>
            <form onSubmit={handleCancelSubmit} className="mt-4 space-y-3" noValidate>
              {cancelError && (
                <div role="alert" className="rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700">
                  {cancelError}
                </div>
              )}
              <div>
                <label htmlFor="cancel-exp-reason" className="mb-1 block text-xs font-semibold uppercase text-slate-600">
                  Cancellation Reason *
                </label>
                <input
                  id="cancel-exp-reason"
                  type="text"
                  value={cancelReason}
                  onChange={(e) => setCancelReason(e.target.value)}
                  placeholder="e.g. Duplicate entry or vendor credit"
                  className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
                />
              </div>
              <div className="flex justify-end gap-2 pt-2">
                <Button variant="secondary" onClick={() => setCancelTarget(null)} disabled={isCancelling}>
                  Keep Active
                </Button>
                <Button
                  type="submit"
                  disabled={isCancelling}
                  className="bg-rose-600 hover:bg-rose-700"
                >
                  {isCancelling ? 'Cancelling...' : 'Confirm Cancel'}
                </Button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
