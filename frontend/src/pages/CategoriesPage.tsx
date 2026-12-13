import { Edit2, FolderTree, Plus, Power, Search, X } from 'lucide-react';
import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { Badge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { Card, CardBody, CardHeader } from '../components/ui/Card';
import { ConfirmDialog } from '../components/ui/ConfirmDialog';
import { EmptyState } from '../components/ui/EmptyState';
import { PageHeader } from '../components/ui/PageHeader';
import { PaginationBar } from '../components/ui/PaginationBar';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { extractErrorMessage, formatDateTime } from '../lib/formatters';
import {
  createCategory,
  deactivateCategory,
  listCategories,
  updateCategory,
  type CategoryDto,
} from '../services/categoryService';
import type { PageResponse } from '../services/categoryService';

type ActiveFilter = 'ALL' | 'ACTIVE' | 'INACTIVE';

export function CategoriesPage() {
  const { user } = useAuth();
  const { showToast } = useToast();
  const canManage = user?.activeRole === 'OWNER' || user?.activeRole === 'ADMIN';

  const [searchInput, setSearchInput] = useState('');
  const [appliedSearch, setAppliedSearch] = useState('');
  const [activeFilter, setActiveFilter] = useState<ActiveFilter>('ALL');
  const [page, setPage] = useState(0);
  const [pageData, setPageData] = useState<PageResponse<CategoryDto> | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);

  const [formOpen, setFormOpen] = useState(false);
  const [editingCategory, setEditingCategory] = useState<CategoryDto | null>(null);
  const [nameInput, setNameInput] = useState('');
  const [descriptionInput, setDescriptionInput] = useState('');
  const [activeInput, setActiveInput] = useState(true);
  const [formError, setFormError] = useState<string | null>(null);
  const [isSaving, setIsSaving] = useState(false);

  const [confirmTarget, setConfirmTarget] = useState<CategoryDto | null>(null);
  const [isDeactivating, setIsDeactivating] = useState(false);

  const loadCategories = useCallback(async () => {
    setIsLoading(true);
    setLoadError(null);
    try {
      const data = await listCategories({
        search: appliedSearch || undefined,
        active:
          activeFilter === 'ALL' ? undefined : activeFilter === 'ACTIVE',
        page,
        size: 10,
      });
      setPageData(data);
    } catch (err) {
      setLoadError(extractErrorMessage(err, 'Failed to load categories.'));
    } finally {
      setIsLoading(false);
    }
  }, [appliedSearch, activeFilter, page]);

  useEffect(() => {
    void loadCategories();
  }, [loadCategories]);

  const handleSearchSubmit = (event: FormEvent) => {
    event.preventDefault();
    setPage(0);
    setAppliedSearch(searchInput.trim());
  };

  const openCreateModal = () => {
    setEditingCategory(null);
    setNameInput('');
    setDescriptionInput('');
    setActiveInput(true);
    setFormError(null);
    setFormOpen(true);
  };

  const openEditModal = (category: CategoryDto) => {
    setEditingCategory(category);
    setNameInput(category.name);
    setDescriptionInput(category.description ?? '');
    setActiveInput(category.active);
    setFormError(null);
    setFormOpen(true);
  };

  const handleFormSubmit = async (event: FormEvent) => {
    event.preventDefault();
    const trimmedName = nameInput.trim();
    const trimmedDesc = descriptionInput.trim();

    if (trimmedName.length < 2 || trimmedName.length > 100) {
      setFormError('Category name must be between 2 and 100 characters.');
      return;
    }
    if (trimmedDesc.length > 255) {
      setFormError('Description cannot exceed 255 characters.');
      return;
    }

    setIsSaving(true);
    setFormError(null);
    try {
      if (editingCategory) {
        await updateCategory(editingCategory.id, {
          name: trimmedName,
          description: trimmedDesc || undefined,
          active: activeInput,
        });
        showToast({
          tone: 'success',
          title: 'Category updated',
          description: `"${trimmedName}" changes saved.`,
        });
      } else {
        await createCategory({
          name: trimmedName,
          description: trimmedDesc || undefined,
        });
        showToast({
          tone: 'success',
          title: 'Category created',
          description: `"${trimmedName}" added to catalog.`,
        });
      }
      setFormOpen(false);
      await loadCategories();
    } catch (err) {
      const msg = extractErrorMessage(err, 'Failed to save category.');
      setFormError(msg);
    } finally {
      setIsSaving(false);
    }
  };

  const handleConfirmDeactivate = async () => {
    if (!confirmTarget) {
      return;
    }
    setIsDeactivating(true);
    try {
      await deactivateCategory(confirmTarget.id);
      showToast({
        tone: 'success',
        title: 'Category deactivated',
        description: `"${confirmTarget.name}" is now inactive.`,
      });
      setConfirmTarget(null);
      await loadCategories();
    } catch (err) {
      showToast({
        tone: 'error',
        title: 'Cannot deactivate category',
        description: extractErrorMessage(err, 'Failed to deactivate category.'),
      });
      setConfirmTarget(null);
    } finally {
      setIsDeactivating(false);
    }
  };

  return (
    <div>
      <PageHeader
        title="Categories"
        subtitle="Organize your business catalog with isolated per-business categories."
        actions={
          canManage ? (
            <Button onClick={openCreateModal}>
              <Plus className="h-4 w-4" aria-hidden="true" />
              Add Category
            </Button>
          ) : (
            <Badge tone="neutral">Read-only (Staff)</Badge>
          )
        }
      />

      <Card className="mb-6">
        <CardBody>
          <form
            onSubmit={handleSearchSubmit}
            className="flex flex-col gap-3 sm:flex-row sm:items-center"
          >
            <div className="relative flex-1">
              <Search
                className="pointer-events-none absolute top-2.5 left-3 h-4 w-4 text-slate-400"
                aria-hidden="true"
              />
              <input
                type="search"
                value={searchInput}
                onChange={(e) => setSearchInput(e.target.value)}
                placeholder="Search categories by name or description..."
                aria-label="Search categories"
                className="w-full rounded-lg border border-slate-300 py-2 pr-3 pl-9 text-sm text-slate-900 focus:border-brand-500 focus:ring-2 focus:ring-brand-500/20 focus:outline-none"
              />
            </div>

            <select
              value={activeFilter}
              onChange={(e) => {
                setPage(0);
                setActiveFilter(e.target.value as ActiveFilter);
              }}
              aria-label="Filter categories by status"
              className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700 focus:border-brand-500 focus:outline-none"
            >
              <option value="ALL">All statuses</option>
              <option value="ACTIVE">Active only</option>
              <option value="INACTIVE">Inactive only</option>
            </select>

            <Button type="submit" variant="secondary">
              Apply
            </Button>
          </form>
        </CardBody>
      </Card>

      {loadError && (
        <div
          role="alert"
          className="mb-6 flex items-center justify-between rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800"
        >
          <span>{loadError}</span>
          <Button variant="secondary" onClick={() => void loadCategories()}>
            Retry
          </Button>
        </div>
      )}

      {isLoading ? (
        <Card>
          <CardBody className="py-12 text-center text-sm text-slate-500">
            Loading categories...
          </CardBody>
        </Card>
      ) : !pageData || pageData.content.length === 0 ? (
        <EmptyState
          icon={<FolderTree className="h-6 w-6" />}
          title="No categories found"
          description={
            appliedSearch || activeFilter !== 'ALL'
              ? 'No categories match your current search or filter.'
              : 'Create your first category to classify products across your catalog.'
          }
        />
      ) : (
        <Card>
          <CardHeader className="flex items-center justify-between">
            <h3 className="text-sm font-semibold text-slate-900">
              Catalog Categories ({pageData.totalElements})
            </h3>
          </CardHeader>
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
              <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wider text-slate-500">
                <tr>
                  <th className="px-4 py-3">Name</th>
                  <th className="px-4 py-3">Description</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3">Updated</th>
                  {canManage && <th className="px-4 py-3 text-right">Actions</th>}
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200 bg-white">
                {pageData.content.map((category) => (
                  <tr key={category.id} className="hover:bg-slate-50/70">
                    <td className="px-4 py-3 font-medium text-slate-900">{category.name}</td>
                    <td className="px-4 py-3 text-slate-600">
                      {category.description || '—'}
                    </td>
                    <td className="px-4 py-3">
                      <Badge tone={category.active ? 'success' : 'neutral'}>
                        {category.active ? 'Active' : 'Inactive'}
                      </Badge>
                    </td>
                    <td className="px-4 py-3 text-xs text-slate-500">
                      {formatDateTime(category.updatedAt)}
                    </td>
                    {canManage && (
                      <td className="px-4 py-3 text-right">
                        <div className="inline-flex items-center gap-1">
                          <Button
                            variant="ghost"
                            onClick={() => openEditModal(category)}
                            aria-label={`Edit ${category.name}`}
                          >
                            <Edit2 className="h-3.5 w-3.5" aria-hidden="true" />
                            Edit
                          </Button>
                          {category.active && (
                            <Button
                              variant="ghost"
                              onClick={() => setConfirmTarget(category)}
                              className="text-rose-600 hover:bg-rose-50 hover:text-rose-700"
                              aria-label={`Deactivate ${category.name}`}
                            >
                              <Power className="h-3.5 w-3.5" aria-hidden="true" />
                              Deactivate
                            </Button>
                          )}
                        </div>
                      </td>
                    )}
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

      {formOpen && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/50 p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="category-modal-title"
        >
          <div className="w-full max-w-md rounded-xl border border-slate-200 bg-white p-6 shadow-xl">
            <div className="flex items-center justify-between">
              <h2 id="category-modal-title" className="text-base font-semibold text-slate-900">
                {editingCategory ? 'Edit Category' : 'Add Category'}
              </h2>
              <button
                type="button"
                onClick={() => setFormOpen(false)}
                className="rounded-md p-1 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
                aria-label="Close category modal"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            <form onSubmit={handleFormSubmit} className="mt-4 space-y-4" noValidate>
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
                  htmlFor="category-name"
                  className="mb-1 block text-xs font-semibold uppercase tracking-wide text-slate-600"
                >
                  Category Name *
                </label>
                <input
                  id="category-name"
                  type="text"
                  required
                  value={nameInput}
                  onChange={(e) => setNameInput(e.target.value)}
                  placeholder="e.g. Beverages"
                  className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-brand-500 focus:outline-none"
                />
              </div>

              <div>
                <label
                  htmlFor="category-description"
                  className="mb-1 block text-xs font-semibold uppercase tracking-wide text-slate-600"
                >
                  Description
                </label>
                <textarea
                  id="category-description"
                  rows={3}
                  value={descriptionInput}
                  onChange={(e) => setDescriptionInput(e.target.value)}
                  placeholder="Optional category notes"
                  className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-brand-500 focus:outline-none"
                />
              </div>

              {editingCategory && (
                <label className="flex items-center gap-2 text-sm text-slate-700">
                  <input
                    type="checkbox"
                    checked={activeInput}
                    onChange={(e) => setActiveInput(e.target.checked)}
                    className="h-4 w-4 rounded border-slate-300 text-brand-600"
                  />
                  <span>Active category</span>
                </label>
              )}

              <div className="flex justify-end gap-2 pt-2">
                <Button
                  variant="secondary"
                  onClick={() => setFormOpen(false)}
                  disabled={isSaving}
                >
                  Cancel
                </Button>
                <Button type="submit" disabled={isSaving}>
                  {isSaving
                    ? 'Saving...'
                    : editingCategory
                      ? 'Save Changes'
                      : 'Create Category'}
                </Button>
              </div>
            </form>
          </div>
        </div>
      )}

      <ConfirmDialog
        open={Boolean(confirmTarget)}
        title="Deactivate category"
        message={
          confirmTarget
            ? `Are you sure you want to deactivate "${confirmTarget.name}"? Deactivation is blocked if active products still belong to this category.`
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
