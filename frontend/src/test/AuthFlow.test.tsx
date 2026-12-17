import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { App } from '../App';
import { AuthProvider } from '../context/AuthContext';
import { getAccessToken, setAccessToken } from '../lib/apiClient';
import * as authService from '../services/authService';
import * as businessService from '../services/businessService';
import * as healthService from '../services/healthService';

describe('SmartBiz Auth, Onboarding & Protected Routes', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    setAccessToken(null);
    window.localStorage.clear();
  });

  it('redirects unauthenticated users from protected dashboard to /login', async () => {
    vi.spyOn(authService, 'refreshAuthSession').mockRejectedValue(new Error('No cookie'));

    render(
      <MemoryRouter initialEntries={['/']}>
        <AuthProvider>
          <App />
        </AuthProvider>
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(screen.getByText('Sign in to SmartBiz')).toBeInTheDocument();
    });
  });

  it('logs in, keeps token in memory (not localStorage), switches business, and logs out', async () => {
    const user = userEvent.setup();
    vi.spyOn(authService, 'refreshAuthSession').mockRejectedValue(new Error('No cookie'));
    vi.spyOn(healthService, 'fetchBackendHealth').mockResolvedValue({
      status: 'UP',
      service: 'smartbiz-backend',
      version: '0.1.0',
      database: 'UP',
      timestamp: '2026-12-06T12:00:00Z',
    });

    const loginAuth: authService.AuthResponse = {
      accessToken: 'jwt-biz-1',
      tokenType: 'Bearer',
      expiresInSeconds: 900,
      user: {
        id: 'u-1',
        fullName: 'Dev User',
        email: 'dev@smartbiz.test',
        activeBusinessId: 'biz-1',
        activeRole: 'OWNER',
        memberships: [
          {
            membershipId: 'm-1',
            businessId: 'biz-1',
            businessName: 'Store One',
            currencyCode: 'USD',
            role: 'OWNER',
            joinedAt: '2026-12-06T10:00:00Z',
          },
          {
            membershipId: 'm-2',
            businessId: 'biz-2',
            businessName: 'Store Two',
            currencyCode: 'INR',
            role: 'STAFF',
            joinedAt: '2026-12-06T10:05:00Z',
          },
        ],
        createdAt: '2026-12-06T10:00:00Z',
        lastLoginAt: '2026-12-06T12:00:00Z',
      },
    };

    const switchedAuth: authService.AuthResponse = {
      ...loginAuth,
      accessToken: 'jwt-biz-2',
      user: {
        ...loginAuth.user,
        activeBusinessId: 'biz-2',
        activeRole: 'STAFF',
      },
    };

    vi.spyOn(authService, 'loginUser').mockResolvedValue(loginAuth);
    const switchSpy = vi.spyOn(authService, 'switchActiveBusiness').mockResolvedValue(switchedAuth);
    const logoutSpy = vi.spyOn(authService, 'logoutUser').mockResolvedValue();

    render(
      <MemoryRouter initialEntries={['/login']}>
        <AuthProvider>
          <App />
        </AuthProvider>
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(screen.getByLabelText('Email address')).toBeInTheDocument();
    });

    await user.type(screen.getByLabelText('Email address'), 'dev@smartbiz.test');
    await user.type(screen.getByLabelText('Password'), 'Password123!');
    await user.click(screen.getByRole('button', { name: 'Sign In' }));

    await waitFor(() => {
      expect(screen.getByText('Platform Dashboard')).toBeInTheDocument();
      expect(screen.getByText(/Active Workspace: Store One/i)).toBeInTheDocument();
    });

    // Token is in memory, never in localStorage
    expect(getAccessToken()).toBe('jwt-biz-1');
    expect(window.localStorage.length).toBe(0);

    // Switch business
    const switcher = screen.getByLabelText('Active business workspace');
    await user.selectOptions(switcher, 'biz-2');

    await waitFor(() => {
      expect(switchSpy).toHaveBeenCalledWith('biz-2');
      expect(getAccessToken()).toBe('jwt-biz-2');
      expect(screen.getByText(/Active Workspace: Store Two \(STAFF\)/i)).toBeInTheDocument();
    });

    // Logout clears token and redirects to /login
    await user.click(screen.getByRole('button', { name: 'Logout' }));

    await waitFor(() => {
      expect(logoutSpy).toHaveBeenCalled();
      expect(getAccessToken()).toBeNull();
      expect(screen.getByText('Sign in to SmartBiz')).toBeInTheDocument();
    });
  });

  it('routes newly registered user without business to /onboarding and completes workspace setup', async () => {
    const user = userEvent.setup();
    vi.spyOn(authService, 'refreshAuthSession').mockRejectedValue(new Error('No cookie'));
    vi.spyOn(healthService, 'fetchBackendHealth').mockResolvedValue({
      status: 'UP',
      service: 'smartbiz-backend',
      version: '0.1.0',
      database: 'UP',
      timestamp: '2026-12-06T12:00:00Z',
    });

    vi.spyOn(authService, 'registerUser').mockResolvedValue({
      accessToken: 'jwt-no-biz',
      tokenType: 'Bearer',
      expiresInSeconds: 900,
      user: {
        id: 'u-2',
        fullName: 'New Founder',
        email: 'founder@smartbiz.test',
        activeBusinessId: null,
        activeRole: null,
        memberships: [],
        createdAt: '2026-12-06T12:00:00Z',
        lastLoginAt: '2026-12-06T12:00:00Z',
      },
    });

    vi.spyOn(businessService, 'createBusiness').mockResolvedValue({
      business: {
        id: 'biz-new',
        name: 'Founder Studio',
        currencyCode: 'USD',
        taxRatePercent: 5,
        invoicePrefix: 'INV',
        address: null,
        phone: null,
        email: null,
        callerRole: 'OWNER',
        createdAt: '2026-12-06T12:01:00Z',
      },
      auth: {
        accessToken: 'jwt-with-biz',
        tokenType: 'Bearer',
        expiresInSeconds: 900,
        user: {
          id: 'u-2',
          fullName: 'New Founder',
          email: 'founder@smartbiz.test',
          activeBusinessId: 'biz-new',
          activeRole: 'OWNER',
          memberships: [
            {
              membershipId: 'm-new',
              businessId: 'biz-new',
              businessName: 'Founder Studio',
              currencyCode: 'USD',
              role: 'OWNER',
              joinedAt: '2026-12-06T12:01:00Z',
            },
          ],
          createdAt: '2026-12-06T12:00:00Z',
          lastLoginAt: '2026-12-06T12:00:00Z',
        },
      },
    });

    render(
      <MemoryRouter initialEntries={['/register']}>
        <AuthProvider>
          <App />
        </AuthProvider>
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(screen.getByText('Create your SmartBiz account')).toBeInTheDocument();
    });

    await user.type(screen.getByLabelText('Full Name'), 'New Founder');
    await user.type(screen.getByLabelText('Work Email'), 'founder@smartbiz.test');
    await user.type(screen.getByLabelText('Password (min 8 characters)'), 'StrongPass123!');
    await user.click(screen.getByRole('button', { name: 'Create Account' }));

    await waitFor(() => {
      expect(screen.getByText('Business Onboarding')).toBeInTheDocument();
    });

    await user.type(screen.getByLabelText('Business Name'), 'Founder Studio');
    await user.click(screen.getByRole('button', { name: 'Create Business & Continue' }));

    await waitFor(() => {
      expect(screen.getByText('Platform Dashboard')).toBeInTheDocument();
      expect(screen.getByText(/Active Workspace: Founder Studio \(OWNER\)/i)).toBeInTheDocument();
    });
  });

  it('skips the refresh request when no session hint cookie exists', async () => {
    document.cookie = 'smartbiz_session_hint=; Max-Age=0; path=/';
    expect(authService.hasSessionHint()).toBe(false);
    const refreshSpy = vi.spyOn(authService, 'refreshAuthSession');

    render(
      <MemoryRouter initialEntries={['/login']}>
        <AuthProvider>
          <App />
        </AuthProvider>
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(screen.getByText('Sign in to SmartBiz')).toBeInTheDocument();
    });
    expect(refreshSpy).not.toHaveBeenCalled();
  });
});
