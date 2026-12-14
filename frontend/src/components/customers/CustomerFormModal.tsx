import { X } from 'lucide-react';
import { useEffect, useState, type FormEvent } from 'react';
import { Button } from '../ui/Button';
import { useToast } from '../../context/ToastContext';
import { extractErrorMessage } from '../../lib/formatters';
import {
  createCustomer,
  updateCustomer,
  type CustomerDto,
} from '../../services/customerService';

interface CustomerFormModalProps {
  open: boolean;
  customer: CustomerDto | null;
  onClose: () => void;
  onSaved: (saved: CustomerDto) => Promise<void> | void;
}

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const PHONE_PATTERN = /^[+]?[0-9\s()-]{7,20}$/;
const GSTIN_PATTERN = /^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$/;

export function CustomerFormModal({
  open,
  customer,
  onClose,
  onSaved,
}: CustomerFormModalProps) {
  const { showToast } = useToast();
  const isEditing = Boolean(customer);

  const [name, setName] = useState('');
  const [customerCode, setCustomerCode] = useState('');
  const [phone, setPhone] = useState('');
  const [email, setEmail] = useState('');
  const [gstin, setGstin] = useState('');
  const [stateCode, setStateCode] = useState('');
  const [address, setAddress] = useState('');
  const [active, setActive] = useState(true);
  const [formError, setFormError] = useState<string | null>(null);
  const [isSaving, setIsSaving] = useState(false);

  useEffect(() => {
    if (!open) {
      return;
    }
    if (customer) {
      setName(customer.name);
      setCustomerCode(customer.customerCode ?? '');
      setPhone(customer.phone ?? '');
      setEmail(customer.email ?? '');
      setGstin(customer.gstin ?? '');
      setStateCode(customer.stateCode ?? '');
      setAddress(customer.address ?? '');
      setActive(customer.active);
    } else {
      setName('');
      setCustomerCode('');
      setPhone('');
      setEmail('');
      setGstin('');
      setStateCode('');
      setAddress('');
      setActive(true);
    }
    setFormError(null);
  }, [open, customer]);

  if (!open) {
    return null;
  }

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault();
    const trimmedName = name.trim();
    const trimmedEmail = email.trim();
    const trimmedPhone = phone.trim();
    const normalizedGstin = gstin.trim().toUpperCase();
    const normalizedState = stateCode.trim().toUpperCase();
    const normalizedCode = customerCode.trim().toUpperCase();
    const trimmedAddress = address.trim();

    if (trimmedName.length < 2 || trimmedName.length > 150) {
      setFormError('Customer name must be between 2 and 150 characters.');
      return;
    }
    if (trimmedEmail && !EMAIL_PATTERN.test(trimmedEmail)) {
      setFormError('Please enter a valid email address.');
      return;
    }
    if (trimmedPhone && !PHONE_PATTERN.test(trimmedPhone)) {
      setFormError('Phone number must be 7 to 20 digits (optional +, spaces, or dashes).');
      return;
    }
    if (normalizedGstin && !GSTIN_PATTERN.test(normalizedGstin)) {
      setFormError('GSTIN must be a valid 15-character uppercase GSTIN (e.g. 27AABCU9603R1ZM).');
      return;
    }

    setIsSaving(true);
    setFormError(null);
    try {
      let saved: CustomerDto;
      if (customer) {
        saved = await updateCustomer(customer.id, {
          name: trimmedName,
          customerCode: normalizedCode || undefined,
          phone: trimmedPhone || undefined,
          email: trimmedEmail || undefined,
          gstin: normalizedGstin || undefined,
          stateCode: normalizedState || undefined,
          address: trimmedAddress || undefined,
          active,
        });
        showToast({
          tone: 'success',
          title: 'Customer updated',
          description: `"${trimmedName}" profile updated.`,
        });
      } else {
        saved = await createCustomer({
          name: trimmedName,
          customerCode: normalizedCode || undefined,
          phone: trimmedPhone || undefined,
          email: trimmedEmail || undefined,
          gstin: normalizedGstin || undefined,
          stateCode: normalizedState || undefined,
          address: trimmedAddress || undefined,
        });
        showToast({
          tone: 'success',
          title: 'Customer added',
          description: `"${trimmedName}" (${saved.customerCode ?? 'NEW'}) saved.`,
        });
      }
      onClose();
      await onSaved(saved);
    } catch (err) {
      setFormError(extractErrorMessage(err, 'Failed to save customer.'));
    } finally {
      setIsSaving(false);
    }
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center overflow-y-auto bg-slate-900/50 p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="customer-form-title"
    >
      <div className="my-8 w-full max-w-xl rounded-xl border border-slate-200 bg-white p-6 shadow-xl">
        <div className="flex items-center justify-between border-b border-slate-100 pb-3">
          <h2 id="customer-form-title" className="text-base font-semibold text-slate-900">
            {isEditing ? 'Edit Customer' : 'Add Customer'}
          </h2>
          <button
            type="button"
            onClick={onClose}
            className="rounded-md p-1 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
            aria-label="Close customer modal"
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
            <div>
              <label
                htmlFor="customer-name"
                className="mb-1 block text-xs font-semibold uppercase tracking-wide text-slate-600"
              >
                Customer Name *
              </label>
              <input
                id="customer-name"
                type="text"
                required
                value={name}
                onChange={(e) => setName(e.target.value)}
                placeholder="e.g. Acme Retail Pvt Ltd"
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-brand-500 focus:outline-none"
              />
            </div>

            <div>
              <label
                htmlFor="customer-code"
                className="mb-1 block text-xs font-semibold uppercase tracking-wide text-slate-600"
              >
                Customer Code
              </label>
              <input
                id="customer-code"
                type="text"
                value={customerCode}
                onChange={(e) => setCustomerCode(e.target.value)}
                placeholder="Auto-generated if blank"
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-brand-500 focus:outline-none"
              />
            </div>

            <div>
              <label
                htmlFor="customer-phone"
                className="mb-1 block text-xs font-semibold uppercase tracking-wide text-slate-600"
              >
                Phone Number
              </label>
              <input
                id="customer-phone"
                type="tel"
                value={phone}
                onChange={(e) => setPhone(e.target.value)}
                placeholder="+91 9876543210"
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-brand-500 focus:outline-none"
              />
            </div>

            <div>
              <label
                htmlFor="customer-email"
                className="mb-1 block text-xs font-semibold uppercase tracking-wide text-slate-600"
              >
                Email
              </label>
              <input
                id="customer-email"
                type="email"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="billing@customer.com"
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-brand-500 focus:outline-none"
              />
            </div>

            <div>
              <label
                htmlFor="customer-gstin"
                className="mb-1 block text-xs font-semibold uppercase tracking-wide text-slate-600"
              >
                GSTIN (Optional)
              </label>
              <input
                id="customer-gstin"
                type="text"
                maxLength={15}
                value={gstin}
                onChange={(e) => setGstin(e.target.value.toUpperCase())}
                placeholder="27AABCU9603R1ZM"
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm uppercase text-slate-900 focus:border-brand-500 focus:outline-none"
              />
            </div>

            <div>
              <label
                htmlFor="customer-state"
                className="mb-1 block text-xs font-semibold uppercase tracking-wide text-slate-600"
              >
                State / Supply Code
              </label>
              <input
                id="customer-state"
                type="text"
                value={stateCode}
                onChange={(e) => setStateCode(e.target.value.toUpperCase())}
                placeholder="e.g. MH, KA, DL"
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm uppercase text-slate-900 focus:border-brand-500 focus:outline-none"
              />
            </div>

            <div className="sm:col-span-2">
              <label
                htmlFor="customer-address"
                className="mb-1 block text-xs font-semibold uppercase tracking-wide text-slate-600"
              >
                Billing Address
              </label>
              <textarea
                id="customer-address"
                rows={2}
                value={address}
                onChange={(e) => setAddress(e.target.value)}
                placeholder="Street, city, postal code"
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-brand-500 focus:outline-none"
              />
            </div>

            {isEditing && (
              <div className="sm:col-span-2">
                <label className="flex items-center gap-2 text-sm text-slate-700">
                  <input
                    type="checkbox"
                    checked={active}
                    onChange={(e) => setActive(e.target.checked)}
                    className="h-4 w-4 rounded border-slate-300 text-brand-600"
                  />
                  <span>Active customer</span>
                </label>
              </div>
            )}
          </div>

          <div className="flex justify-end gap-2 border-t border-slate-100 pt-4">
            <Button variant="secondary" onClick={onClose} disabled={isSaving}>
              Cancel
            </Button>
            <Button type="submit" disabled={isSaving}>
              {isSaving ? 'Saving...' : isEditing ? 'Save Changes' : 'Create Customer'}
            </Button>
          </div>
        </form>
      </div>
    </div>
  );
}
