import { useState, type FormEvent } from 'react';
import { Building2, LogOut } from 'lucide-react';
import { useNavigate } from 'react-router-dom';
import { Button } from '../components/ui/Button';
import { Card, CardBody, CardHeader } from '../components/ui/Card';
import { useAuth } from '../context/AuthContext';
import { ApiClientError } from '../lib/apiClient';

export function OnboardingPage() {
  const { user, onboardBusiness, logout } = useAuth();
  const navigate = useNavigate();

  const [name, setName] = useState('');
  const [currencyCode, setCurrencyCode] = useState('USD');
  const [taxRatePercent, setTaxRatePercent] = useState('0');
  const [invoicePrefix, setInvoicePrefix] = useState('INV');
  const [address, setAddress] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  async function handleSubmit(e: FormEvent) {
    e.preventDefault();
    setError(null);
    setSubmitting(true);
    try {
      await onboardBusiness({
        name: name.trim(),
        currencyCode: currencyCode.trim().toUpperCase(),
        taxRatePercent: Number(taxRatePercent) || 0,
        invoicePrefix: invoicePrefix.trim().toUpperCase() || 'INV',
        address: address.trim() || undefined,
      });
      navigate('/', { replace: true });
    } catch (err) {
      if (err instanceof ApiClientError) {
        setError(err.message);
      } else {
        setError('Unable to create business workspace.');
      }
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="flex min-h-screen items-center justify-center bg-slate-100 px-4 py-12">
      <div className="w-full max-w-lg">
        <div className="mb-6 flex items-center justify-between">
          <div>
            <h1 className="text-2xl font-bold tracking-tight text-slate-900">Business Onboarding</h1>
            <p className="mt-1 text-sm text-slate-500">
              Signed in as <span className="font-medium text-slate-700">{user?.email}</span>
            </p>
          </div>
          <Button variant="secondary" onClick={() => void logout()}>
            <LogOut className="h-4 w-4" />
            <span>Logout</span>
          </Button>
        </div>

        <Card>
          <CardHeader className="flex items-center gap-2">
            <Building2 className="h-5 w-5 text-brand-600" aria-hidden="true" />
            <h2 className="text-base font-semibold text-slate-900">Create a Business Workspace</h2>
          </CardHeader>
          <CardBody>
            <form onSubmit={(e) => void handleSubmit(e)} className="space-y-4">
              {error && (
                <div
                  role="alert"
                  className="rounded-lg border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-sm text-rose-700"
                >
                  {error}
                </div>
              )}

              <div>
                <label htmlFor="biz-name" className="mb-1.5 block text-sm font-medium text-slate-700">
                  Business Name
                </label>
                <input
                  id="biz-name"
                  type="text"
                  required
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-brand-500 focus:outline-none focus:ring-2 focus:ring-brand-500/20"
                  placeholder="Acme Retail Pvt Ltd"
                />
              </div>

              <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
                <div>
                  <label htmlFor="biz-currency" className="mb-1.5 block text-sm font-medium text-slate-700">
                    Currency
                  </label>
                  <select
                    id="biz-currency"
                    value={currencyCode}
                    onChange={(e) => setCurrencyCode(e.target.value)}
                    className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-brand-500 focus:outline-none"
                  >
                    <option value="USD">USD</option>
                    <option value="INR">INR</option>
                    <option value="EUR">EUR</option>
                    <option value="GBP">GBP</option>
                  </select>
                </div>

                <div>
                  <label htmlFor="biz-tax" className="mb-1.5 block text-sm font-medium text-slate-700">
                    Default Tax (%)
                  </label>
                  <input
                    id="biz-tax"
                    type="number"
                    min="0"
                    max="100"
                    step="0.01"
                    value={taxRatePercent}
                    onChange={(e) => setTaxRatePercent(e.target.value)}
                    className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-brand-500 focus:outline-none"
                  />
                </div>

                <div>
                  <label htmlFor="biz-prefix" className="mb-1.5 block text-sm font-medium text-slate-700">
                    Invoice Prefix
                  </label>
                  <input
                    id="biz-prefix"
                    type="text"
                    maxLength={20}
                    value={invoicePrefix}
                    onChange={(e) => setInvoicePrefix(e.target.value)}
                    className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-brand-500 focus:outline-none"
                  />
                </div>
              </div>

              <div>
                <label htmlFor="biz-address" className="mb-1.5 block text-sm font-medium text-slate-700">
                  Business Address <span className="font-normal text-slate-400">(optional)</span>
                </label>
                <input
                  id="biz-address"
                  type="text"
                  value={address}
                  onChange={(e) => setAddress(e.target.value)}
                  className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-brand-500 focus:outline-none"
                  placeholder="123 Commerce Street"
                />
              </div>

              <div className="flex items-center justify-end gap-3 pt-2">
                {user?.activeBusinessId && (
                  <Button variant="secondary" onClick={() => navigate('/')}>
                    Cancel
                  </Button>
                )}
                <Button type="submit" disabled={submitting}>
                  {submitting ? 'Creating Workspace...' : 'Create Business & Continue'}
                </Button>
              </div>
            </form>
          </CardBody>
        </Card>
      </div>
    </div>
  );
}
