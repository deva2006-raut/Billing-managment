import { render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { App } from '../App';
import { AuthProvider } from '../context/AuthContext';
import { setAccessToken } from '../lib/apiClient';
import * as authService from '../services/authService';
import * as categoryService from '../services/categoryService';
import * as healthService from '../services/healthService';
import * as productService from '../services/productService';

const MOCK_AUTH_RESPONSE: authService.AuthResponse = {
  accessToken: 'mock-jwt-token',
  tokenType: 'Bearer',
  expiresInSeconds: 900,
  user: {
    id: 'user-1',
    fullName: 'Alice Owner',
    email: 'alice@smartbiz.test',
    activeBusinessId: 'biz-1',
    activeRole: 'OWNER',
    memberships: [
      {
        membershipId: 'mem-1',
        businessId: 'biz-1',
        businessName: 'Alice Retail',
        currencyCode: 'USD',
        role: 'OWNER',
        joinedAt: '2026-12-06T10:00:00Z',
      },
    ],
    createdAt: '2026-12-06T10:00:00Z',
    lastLoginAt: '2026-12-06T10:00:00Z',
  },
};

describe('SmartBiz AppShell & Routing', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    setAccessToken(null);
  });

  it('renders sidebar navigation, workspace role, and live backend health status when authenticated', async () => {
    vi.spyOn(authService, 'refreshAuthSession').mockResolvedValue(MOCK_AUTH_RESPONSE);
    vi.spyOn(healthService, 'fetchBackendHealth').mockResolvedValue({
      status: 'UP',
      service: 'smartbiz-backend',
      version: '0.1.0',
      database: 'UP',
      timestamp: '2026-12-06T10:30:00Z',
    });

    render(
      <MemoryRouter initialEntries={['/']}>
        <AuthProvider>
          <App />
        </AuthProvider>
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(screen.getByText('SmartBiz')).toBeInTheDocument();
      expect(screen.getByText('API Online')).toBeInTheDocument();
      expect(screen.getByText('smartbiz-backend')).toBeInTheDocument();
    });

    expect(screen.getByRole('link', { name: /Categories/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Products/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Inventory/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /AI Insights/i })).toBeInTheDocument();
    expect(screen.getByText('OWNER')).toBeInTheDocument();

    // Mobile top bar guards: shrinkable/truncated title, compact status, fixed-width selector, visible Logout action.
    expect(screen.getByRole('banner')).toHaveClass('min-w-0');
    expect(screen.getByText('API Online')).toHaveClass('hidden', 'sm:inline');
    expect(screen.getByLabelText('Active business workspace')).toHaveClass('w-[120px]');
    expect(screen.getByRole('button', { name: 'Logout' })).toHaveClass('shrink-0');
  });

  it('shows offline state cleanly when backend health fails', async () => {
    vi.spyOn(authService, 'refreshAuthSession').mockResolvedValue(MOCK_AUTH_RESPONSE);
    vi.spyOn(healthService, 'fetchBackendHealth').mockRejectedValue(
      new Error('Unable to reach the SmartBiz backend API.'),
    );

    render(
      <MemoryRouter initialEntries={['/']}>
        <AuthProvider>
          <App />
        </AuthProvider>
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(screen.getByText('API Offline')).toBeInTheDocument();
      expect(screen.getByText('Unable to reach the SmartBiz backend API.')).toBeInTheDocument();
    });
  });

  it('renders live Products page on /products route when authenticated', async () => {
    vi.spyOn(authService, 'refreshAuthSession').mockResolvedValue(MOCK_AUTH_RESPONSE);
    vi.spyOn(healthService, 'fetchBackendHealth').mockResolvedValue({
      status: 'UP',
      service: 'smartbiz-backend',
      version: '0.1.0',
      database: 'UP',
      timestamp: '2026-12-06T10:30:00Z',
    });
    vi.spyOn(productService, 'listProducts').mockResolvedValue({
      content: [],
      page: 0,
      size: 10,
      totalElements: 0,
      totalPages: 0,
      first: true,
      last: true,
    });
    vi.spyOn(categoryService, 'listCategories').mockResolvedValue({
      content: [],
      page: 0,
      size: 100,
      totalElements: 0,
      totalPages: 0,
      first: true,
      last: true,
    });

    render(
      <MemoryRouter initialEntries={['/products']}>
        <AuthProvider>
          <App />
        </AuthProvider>
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(screen.getByText('No products found')).toBeInTheDocument();
      expect(screen.getByText('API Online')).toBeInTheDocument();
    });
  });
});
