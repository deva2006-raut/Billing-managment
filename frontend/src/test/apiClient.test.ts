import { AxiosError, AxiosHeaders } from 'axios';
import { describe, expect, it, vi } from 'vitest';
import { ApiClientError, apiClient, normalizeAxiosError } from '../lib/apiClient';
import { refreshAuthSession } from '../services/authService';

describe('apiClient error normalization', () => {
  it('normalizes RFC 7807 ProblemDetail payloads into ApiClientError', () => {
    const axiosError = new AxiosError(
      'Request failed with status code 400',
      'ERR_BAD_REQUEST',
      undefined,
      undefined,
      {
        status: 400,
        statusText: 'Bad Request',
        headers: {},
        config: { headers: new AxiosHeaders() },
        data: {
          status: 400,
          title: 'Validation Error',
          detail: 'Request validation failed.',
          errors: [{ field: 'name', message: 'must not be blank' }],
        },
      },
    );

    const normalized = normalizeAxiosError(axiosError);
    expect(normalized).toBeInstanceOf(ApiClientError);
    expect(normalized.status).toBe(400);
    expect(normalized.title).toBe('Validation Error');
    expect(normalized.message).toBe('Request validation failed.');
    expect(normalized.errors).toEqual([{ field: 'name', message: 'must not be blank' }]);
  });

  it('handles network errors gracefully', () => {
    const networkError = new AxiosError('Network Error', 'ERR_NETWORK');
    const normalized = normalizeAxiosError(networkError);
    expect(normalized.status).toBe(0);
    expect(normalized.title).toBe('Network Error');
  });

  it('normalizes 503 proxy unavailable errors clearly', () => {
    const proxyError = new AxiosError(
      'Request failed with status code 503',
      'ERR_BAD_RESPONSE',
      undefined,
      undefined,
      {
        status: 503,
        statusText: 'Service Unavailable',
        headers: {},
        config: { headers: new AxiosHeaders() },
        data: {
          status: 503,
          title: 'Backend Unavailable',
          detail: 'Spring Boot backend (127.0.0.1:8080) is not running or unreachable.',
        },
      },
    );

    const normalized = normalizeAxiosError(proxyError);
    expect(normalized.status).toBe(503);
    expect(normalized.title).toBe('Backend Unavailable');
    expect(normalized.message).toContain('127.0.0.1:8080');
  });

  it('deduplicates concurrent refreshAuthSession calls (StrictMode safe)', async () => {
    const getSpy = vi.spyOn(apiClient, 'get').mockResolvedValue({
      data: { token: 'csrf-123', headerName: 'X-XSRF-TOKEN' },
    });
    const postSpy = vi.spyOn(apiClient, 'post').mockResolvedValue({
      data: { accessToken: 'fresh-jwt', tokenType: 'Bearer', expiresInSeconds: 900, user: {} },
    });

    const [r1, r2] = await Promise.all([refreshAuthSession(), refreshAuthSession()]);
    expect(r1.accessToken).toBe('fresh-jwt');
    expect(r2.accessToken).toBe('fresh-jwt');
    expect(postSpy).toHaveBeenCalledTimes(1);

    getSpy.mockRestore();
    postSpy.mockRestore();
  });
});
