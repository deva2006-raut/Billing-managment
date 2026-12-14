import { Edit2, Eye, Plus, Power, Search, Users } from 'lucide-react';
import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { CustomerDetailModal } from '../components/customers/CustomerDetailModal';
import { CustomerFormModal } from '../components/customers/CustomerFormModal';
import { Badge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { Card, CardBody, CardHeader } from '../components/ui/Card';
import { ConfirmDialog } from '../components/ui/ConfirmDialog';
import { EmptyState } from '../components/ui/EmptyState';
import { PageHeader } from '../components/ui/PageHeader';
import { PaginationBar } from '../components/ui/PaginationBar';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { extractErrorMessage } from '../lib/formatters';
import type { PageResponse } from '../services/categoryService';
import {
  deactivateCustomer,
  listCustomers,
  type CustomerDto,
} from '../services/customerService';

type StatusFilter = 'ALL' | 'ACTIVE' | 'INACTIVE';

export function CustomersPage() {
  const { user } = useAuth();
  const { showToast } = useToast();
  const canDeactivate = user?.activeRole === 'OWNER' || user?.activeRole === 'ADMIN';
  const activeBusiness = user?.memberships.find(
    (m) => m.businessId === user.activeBusinessId,
  );
  const currencyCode = activeBusiness?.currencyCode ?? 'USD';

  const [searchInput, setSearchInput] = useState('');
  const [appliedSearch, setAppliedSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState<StatusFilter>('ALL');
  const [page, setPage] = useState(0);

  const [pageData, setPageData] = useState<PageResponse<CustomerDto> | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);

  const [formOpen, setFormOpen] = useState(false);
  const [editingCustomer, setEditingCustomer] = useState<CustomerDto | null>(null);
  const [detailCustomer, setDetailCustomer] = useState<CustomerDto | null>(null);
  const [confirmTarget, setConfirmTarget] = useState<CustomerDto | null>(null);
  const [isDeactivating, setIsDeactivating] = useState(false);

  const loadCustomers = useCallback(async () => {
    setIsLoading(true);
    setLoadError(null);
    try {
      const data = await listCustomers({
        search: appliedSearch || undefined,
        active: statusFilter === 'ALL' ? undefined : statusFilter === 'ACTIVE',
        page,
        size: 10,
      });
      setPageData(data);
    } catch (err) {
      setLoadError(extractErrorMessage(err, 'Failed to load customers.'));
    } finally {
      setIsLoading(false);
    }
  }, [appliedSearch, statusFilter, page]);

  useEffect(() => {
    void loadCustomers();
  }, [loadCustomers]);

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
      await deactivateCustomer(confirmTarget.id);
      showToast({
        tone: 'success',
        title: 'Customer deactivated',
        description: `"${confirmTarget.name}" marked inactive.`,
      });
      setConfirmTarget(null);
      await loadCustomers();
    } catch (err) {
      showToast({
        tone: 'error',
        title: 'Failed to deactivate customer',
        description: extractErrorMessage(err, 'Could not deactivate customer.'),
      });
      setConfirmTarget(null);
    } finally {
      setIsDeactivating(false);
    }
  };

  return (
    <div>
      <PageHeader
        title="Customers"
        subtitle="Manage customer profiles, GSTIN tax IDs, and purchase history."
        actions={
          <Button
            onClick={() => {
              setEditingCustomer(null);
              setFormOpen(true);
            }}
          >
            <Plus className="h-4 w-4" aria-hidden="true" />
            Add Customer
          </Button>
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
                placeholder="Search by name, code, phone, email, or GSTIN..."
                aria-label="Search customers"
                className="w-full rounded-lg border border-slate-300 py-2 pr-3 pl-9 text-sm text-slate-900 focus:border-brand-500 focus:outline-none"
              />
            </div>

            <select
              value={statusFilter}
              onChange={(e) => {
                setPage(0);
                setStatusFilter(e.target.value as StatusFilter);
              }}
              aria-label="Filter customers by status"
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
          <Button variant="secondary" onClick={() => void loadCustomers()}>
            Retry
          </Button>
        </div>
      )}

      {isLoading ? (
        <Card>
          <CardBody className="py-12 text-center text-sm text-slate-500">
            Loading customers...
          </CardBody>
        </Card>
      ) : !pageData || pageData.content.length === 0 ? (
        <EmptyState
          icon={<Users className="h-6 w-6" />}
          title="No customers found"
          description={
            appliedSearch || statusFilter !== 'ALL'
              ? 'No customers match your current search or filter.'
              : 'Add your first customer for faster POS checkout and GST invoicing.'
          }
        />
      ) : (
        <Card>
          <CardHeader className="flex items-center justify-between">
            <h3 className="text-sm font-semibold text-slate-900">
              Customer Directory ({pageData.totalElements})
            </h3>
          </CardHeader>
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
              <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wider text-slate-500">
                <tr>
                  <th className="px-4 py-3">Customer</th>
                  <th className="px-4 py-3">Contact</th>
                  <th className="px-4 py-3">GSTIN / State</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200 bg-white">
                {pageData.content.map((customer) => (
                  <tr key={customer.id} className="hover:bg-slate-50/70">
                    <td className="px-4 py-3">
                      <div className="font-medium text-slate-900">{customer.name}</div>
                      <div className="font-mono text-xs text-slate-500">
                        {customer.customerCode || '—'}
                      </div>
                    </td>
                    <td className="px-4 py-3 text-xs text-slate-600">
                      <div>{customer.phone || '—'}</div>
                      <div>{customer.email || '—'}</div>
                    </td>
                    <td className="px-4 py-3 text-xs text-slate-600">
                      <div className="font-mono">{customer.gstin || 'Unregistered'}</div>
                      <div>{customer.stateCode ? `State: ${customer.stateCode}` : '—'}</div>
                    </td>
                    <td className="px-4 py-3">
                      <Badge tone={customer.active ? 'success' : 'neutral'}>
                        {customer.active ? 'Active' : 'Inactive'}
                      </Badge>
                    </td>
                    <td className="px-4 py-3 text-right">
                      <div className="inline-flex items-center gap-1">
                        <Button
                          variant="ghost"
                          onClick={() => setDetailCustomer(customer)}
                          aria-label={`View ${customer.name}`}
                        >
                          <Eye className="h-3.5 w-3.5" aria-hidden="true" />
                          View
                        </Button>
                        <Button
                          variant="ghost"
                          onClick={() => {
                            setEditingCustomer(customer);
                            setFormOpen(true);
                          }}
                          aria-label={`Edit ${customer.name}`}
                        >
                          <Edit2 className="h-3.5 w-3.5" aria-hidden="true" />
                          Edit
                        </Button>
                        {canDeactivate && customer.active && (
                          <Button
                            variant="ghost"
                            onClick={() => setConfirmTarget(customer)}
                            className="text-rose-600 hover:bg-rose-50 hover:text-rose-700"
                            aria-label={`Deactivate ${customer.name}`}
                          >
                            <Power className="h-3.5 w-3.5" aria-hidden="true" />
                            Deactivate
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
            page={pageData.page}
            totalPages={pageData.totalPages}
            totalElements={pageData.totalElements}
            size={pageData.size}
            onPageChange={setPage}
          />
        </Card>
      )}

      <CustomerFormModal
        open={formOpen}
        customer={editingCustomer}
        onClose={() => setFormOpen(false)}
        onSaved={loadCustomers}
      />

      <CustomerDetailModal
        customer={detailCustomer}
        currencyCode={currencyCode}
        onClose={() => setDetailCustomer(null)}
      />

      <ConfirmDialog
        open={Boolean(confirmTarget)}
        title="Deactivate customer"
        message={
          confirmTarget
            ? `Deactivate "${confirmTarget.name}"? Existing invoices will retain customer snapshots.`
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
