import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { Building2, Shield, UserPlus, Users } from 'lucide-react';
import { Badge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { Card, CardBody, CardHeader } from '../components/ui/Card';
import { PageHeader } from '../components/ui/PageHeader';
import { useAuth } from '../context/AuthContext';
import { ApiClientError } from '../lib/apiClient';
import type { Role } from '../services/authService';
import {
  addBusinessMember,
  getBusinessById,
  listBusinessMembers,
  updateBusinessMemberRole,
  type BusinessDto,
  type BusinessMemberDto,
} from '../services/businessService';

export function SettingsPage() {
  const { user } = useAuth();
  const businessId = user?.activeBusinessId;
  const callerRole = user?.activeRole;

  const [business, setBusiness] = useState<BusinessDto | null>(null);
  const [members, setMembers] = useState<BusinessMemberDto[]>([]);
  const [inviteEmail, setInviteEmail] = useState('');
  const [inviteRole, setInviteRole] = useState<Role>('STAFF');
  const [statusMessage, setStatusMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const [isAddingMember, setIsAddingMember] = useState(false);
  const [updatingMembershipId, setUpdatingMembershipId] = useState<string | null>(null);

  const loadWorkspace = useCallback(async () => {
    if (!businessId) return;
    setLoading(true);
    setError(null);
    try {
      const [biz, memberList] = await Promise.all([
        getBusinessById(businessId),
        listBusinessMembers(businessId),
      ]);
      setBusiness(biz);
      setMembers(memberList);
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Unable to load workspace settings.');
    } finally {
      setLoading(false);
    }
  }, [businessId]);

  useEffect(() => {
    void loadWorkspace();
  }, [loadWorkspace]);

  const canManageMembers = callerRole === 'OWNER' || callerRole === 'ADMIN';
  const isOwner = callerRole === 'OWNER';

  async function handleAddMember(e: FormEvent) {
    e.preventDefault();
    if (!businessId || isAddingMember) return;
    setIsAddingMember(true);
    setError(null);
    setStatusMessage(null);
    try {
      await addBusinessMember(businessId, { email: inviteEmail.trim(), role: inviteRole });
      setInviteEmail('');
      setStatusMessage('Team member added to workspace.');
      await loadWorkspace();
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Unable to add member.');
    } finally {
      setIsAddingMember(false);
    }
  }

  async function handleRoleChange(membershipId: string, role: Role) {
    if (!businessId || updatingMembershipId) return;
    setUpdatingMembershipId(membershipId);
    setError(null);
    setStatusMessage(null);
    try {
      await updateBusinessMemberRole(businessId, membershipId, role);
      setStatusMessage('Member role updated.');
      await loadWorkspace();
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Unable to update role.');
    } finally {
      setUpdatingMembershipId(null);
    }
  }

  return (
    <div>
      <PageHeader
        title="Workspace & Account Settings"
        subtitle="Manage your profile, active business tenant, and role-based team access."
      />

      {error && (
        <div role="alert" className="mb-4 rounded-lg border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-700">
          {error}
        </div>
      )}
      {statusMessage && (
        <div className="mb-4 rounded-lg border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-700">
          {statusMessage}
        </div>
      )}

      <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
        <Card>
          <CardHeader className="flex items-center justify-between">
            <div className="flex items-center gap-2">
              <Shield className="h-4 w-4 text-brand-600" aria-hidden="true" />
              <h3 className="text-sm font-semibold text-slate-900">Authenticated User</h3>
            </div>
            {callerRole && <Badge tone="brand">{callerRole}</Badge>}
          </CardHeader>
          <CardBody className="space-y-3 text-sm">
            <dl className="grid grid-cols-1 gap-3 sm:grid-cols-2">
              <div>
                <dt className="text-xs text-slate-500">Full Name</dt>
                <dd className="font-medium text-slate-900">{user?.fullName}</dd>
              </div>
              <div>
                <dt className="text-xs text-slate-500">Email</dt>
                <dd className="font-medium text-slate-900">{user?.email}</dd>
              </div>
              <div>
                <dt className="text-xs text-slate-500">Memberships</dt>
                <dd className="font-medium text-slate-900">{user?.memberships.length ?? 0} business(es)</dd>
              </div>
              <div>
                <dt className="text-xs text-slate-500">Account Created</dt>
                <dd className="font-medium text-slate-900">
                  {user?.createdAt ? new Date(user.createdAt).toLocaleDateString() : '—'}
                </dd>
              </div>
            </dl>
          </CardBody>
        </Card>

        <Card>
          <CardHeader className="flex items-center justify-between">
            <div className="flex items-center gap-2">
              <Building2 className="h-4 w-4 text-brand-600" aria-hidden="true" />
              <h3 className="text-sm font-semibold text-slate-900">Active Business Tenant</h3>
            </div>
            {business && <Badge tone="success">{business.currencyCode}</Badge>}
          </CardHeader>
          <CardBody className="text-sm">
            {business ? (
              <dl className="grid grid-cols-2 gap-3">
                <div>
                  <dt className="text-xs text-slate-500">Name</dt>
                  <dd className="font-medium text-slate-900">{business.name}</dd>
                </div>
                <div>
                  <dt className="text-xs text-slate-500">Invoice Prefix</dt>
                  <dd className="font-medium text-slate-900">{business.invoicePrefix}</dd>
                </div>
                <div>
                  <dt className="text-xs text-slate-500">Tax Rate</dt>
                  <dd className="font-medium text-slate-900">{business.taxRatePercent}%</dd>
                </div>
                <div>
                  <dt className="text-xs text-slate-500">Your Role</dt>
                  <dd className="font-medium text-slate-900">{business.callerRole}</dd>
                </div>
              </dl>
            ) : (
              <p className="text-slate-500">{loading ? 'Loading business details...' : 'No active business selected.'}</p>
            )}
          </CardBody>
        </Card>
      </div>

      <Card className="mt-6">
        <CardHeader className="flex items-center justify-between">
          <div className="flex items-center gap-2">
            <Users className="h-4 w-4 text-brand-600" aria-hidden="true" />
            <h3 className="text-sm font-semibold text-slate-900">Business Memberships & Roles</h3>
          </div>
          <Badge tone="neutral">{members.length} members</Badge>
        </CardHeader>
        <CardBody className="space-y-5">
          {canManageMembers && (
            <form onSubmit={(e) => void handleAddMember(e)} className="flex flex-col gap-3 rounded-lg border border-slate-200 bg-slate-50 p-4 sm:flex-row sm:items-end">
              <div className="flex-1">
                <label htmlFor="member-email" className="mb-1 block text-xs font-medium text-slate-600">
                  Existing User Email
                </label>
                <input
                  id="member-email"
                  type="email"
                  required
                  value={inviteEmail}
                  onChange={(e) => setInviteEmail(e.target.value)}
                  className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-brand-500 focus:outline-none"
                  placeholder="teammate@company.com"
                />
              </div>
              <div className="sm:w-40">
                <label htmlFor="member-role" className="mb-1 block text-xs font-medium text-slate-600">
                  Role
                </label>
                <select
                  id="member-role"
                  value={inviteRole}
                  onChange={(e) => setInviteRole(e.target.value as Role)}
                  className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-brand-500 focus:outline-none"
                >
                  <option value="STAFF">STAFF</option>
                  <option value="ADMIN">ADMIN</option>
                  {isOwner && <option value="OWNER">OWNER</option>}
                </select>
              </div>
              <Button type="submit" disabled={isAddingMember}>
                <UserPlus className="h-4 w-4" />
                <span>{isAddingMember ? 'Adding...' : 'Add Member'}</span>
              </Button>
            </form>
          )}

          <div className="overflow-x-auto">
            <table className="w-full text-left text-sm">
              <thead>
                <tr className="border-b border-slate-200 text-xs uppercase text-slate-500">
                  <th className="py-2.5 pr-4">Member</th>
                  <th className="py-2.5 pr-4">Email</th>
                  <th className="py-2.5 pr-4">Role</th>
                  {isOwner && <th className="py-2.5">Manage Role</th>}
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {members.map((m) => (
                  <tr key={m.membershipId}>
                    <td className="py-3 pr-4 font-medium text-slate-900">{m.fullName}</td>
                    <td className="py-3 pr-4 text-slate-600">{m.email}</td>
                    <td className="py-3 pr-4">
                      <Badge tone={m.role === 'OWNER' ? 'brand' : m.role === 'ADMIN' ? 'success' : 'neutral'}>
                        {m.role}
                      </Badge>
                    </td>
                    {isOwner && (
                      <td className="py-3">
                        <select
                          aria-label={`Role for ${m.email}`}
                          value={m.role}
                          disabled={updatingMembershipId === m.membershipId}
                          onChange={(e) => void handleRoleChange(m.membershipId, e.target.value as Role)}
                          className="rounded-md border border-slate-300 bg-white px-2 py-1 text-xs text-slate-700 disabled:opacity-60"
                        >
                          <option value="OWNER">OWNER</option>
                          <option value="ADMIN">ADMIN</option>
                          <option value="STAFF">STAFF</option>
                        </select>
                      </td>
                    )}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </CardBody>
      </Card>
    </div>
  );
}
