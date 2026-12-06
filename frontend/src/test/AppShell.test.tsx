import { render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import { App } from '../App';
import * as healthService from '../services/healthService';

describe('SmartBiz AppShell & Routing', () => {
  it('renders sidebar navigation and live backend health status', async () => {
    vi.spyOn(healthService, 'fetchBackendHealth').mockResolvedValue({
      status: 'UP',
      service: 'smartbiz-backend',
      version: '0.1.0',
      database: 'UP',
      timestamp: '2026-12-06T10:30:00Z',
    });

    render(
      <MemoryRouter initialEntries={['/']}>
        <App />
      </MemoryRouter>,
    );

    expect(screen.getByText('SmartBiz')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Products/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /AI Insights/i })).toBeInTheDocument();

    await waitFor(() => {
      expect(screen.getByText('API Online')).toBeInTheDocument();
      expect(screen.getByText('smartbiz-backend')).toBeInTheDocument();
    });
  });

  it('shows offline state cleanly when backend health fails', async () => {
    vi.spyOn(healthService, 'fetchBackendHealth').mockRejectedValue(
      new Error('Unable to reach the SmartBiz backend API.'),
    );

    render(
      <MemoryRouter initialEntries={['/']}>
        <App />
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(screen.getByText('API Offline')).toBeInTheDocument();
      expect(screen.getByText('Unable to reach the SmartBiz backend API.')).toBeInTheDocument();
    });
  });

  it('renders Phase 2 placeholder on /products route', async () => {
    vi.spyOn(healthService, 'fetchBackendHealth').mockResolvedValue({
      status: 'UP',
      service: 'smartbiz-backend',
      version: '0.1.0',
      database: 'UP',
      timestamp: '2026-12-06T10:30:00Z',
    });

    render(
      <MemoryRouter initialEntries={['/products']}>
        <App />
      </MemoryRouter>,
    );

    expect(screen.getByText('Products & Inventory Module Scheduled')).toBeInTheDocument();
    await waitFor(() => {
      expect(screen.getByText('API Online')).toBeInTheDocument();
    });
  });
});
