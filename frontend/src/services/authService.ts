import { apiClient, readCookie } from '../lib/apiClient';

export const SESSION_HINT_COOKIE = 'smartbiz_session_hint';

/** Non-secret marker set by backend auth endpoints so guests skip /auth/refresh. */
export function hasSessionHint(): boolean {
  return readCookie(SESSION_HINT_COOKIE) === '1';
}

export type Role = 'OWNER' | 'ADMIN' | 'STAFF';

export interface MembershipSummary {
  membershipId: string;
  businessId: string;
  businessName: string;
  currencyCode: string;
  role: Role;
  joinedAt: string;
}

export interface UserProfile {
  id: string;
  fullName: string;
  email: string;
  activeBusinessId: string | null;
  activeRole: Role | null;
  memberships: MembershipSummary[];
  createdAt: string;
  lastLoginAt: string | null;
}

export interface AuthResponse {
  accessToken: string;
  tokenType: string;
  expiresInSeconds: number;
  user: UserProfile;
}

export interface RegisterPayload {
  fullName: string;
  email: string;
  password: string;
  businessName?: string;
}

export interface LoginPayload {
  email: string;
  password: string;
}

export async function ensureCsrfCookie(): Promise<string | null> {
  const existing = readCookie('XSRF-TOKEN');
  if (existing) {
    return existing;
  }
  const response = await apiClient.get<{ token: string; headerName: string }>('/auth/csrf');
  return response.data.token;
}

export async function registerUser(payload: RegisterPayload): Promise<AuthResponse> {
  const response = await apiClient.post<AuthResponse>('/auth/register', payload);
  return response.data;
}

export async function loginUser(payload: LoginPayload): Promise<AuthResponse> {
  const response = await apiClient.post<AuthResponse>('/auth/login', payload);
  return response.data;
}

let inFlightRefresh: Promise<AuthResponse> | null = null;

export async function refreshAuthSession(): Promise<AuthResponse> {
  if (inFlightRefresh) {
    return inFlightRefresh;
  }

  inFlightRefresh = (async () => {
    const csrfToken = await ensureCsrfCookie();
    const response = await apiClient.post<AuthResponse>(
      '/auth/refresh',
      {},
      csrfToken ? { headers: { 'X-XSRF-TOKEN': csrfToken } } : undefined,
    );
    return response.data;
  })().finally(() => {
    inFlightRefresh = null;
  });

  return inFlightRefresh;
}

export async function logoutUser(): Promise<void> {
  const csrfToken = await ensureCsrfCookie();
  await apiClient.post(
    '/auth/logout',
    {},
    csrfToken ? { headers: { 'X-XSRF-TOKEN': csrfToken } } : undefined,
  );
}

export async function fetchCurrentUser(): Promise<UserProfile> {
  const response = await apiClient.get<UserProfile>('/auth/me');
  return response.data;
}

export async function switchActiveBusiness(businessId: string): Promise<AuthResponse> {
  const response = await apiClient.post<AuthResponse>('/auth/switch-business', { businessId });
  return response.data;
}
