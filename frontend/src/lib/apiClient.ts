import axios, { AxiosError, AxiosInstance, InternalAxiosRequestConfig } from 'axios';

export interface ProblemDetailError {
  status: number;
  title: string;
  detail: string;
  instance?: string;
  errors?: Array<{ field: string; message: string }>;
}

export class ApiClientError extends Error {
  readonly status: number;
  readonly title: string;
  readonly errors?: Array<{ field: string; message: string }>;

  constructor(problem: ProblemDetailError) {
    super(problem.detail);
    this.name = 'ApiClientError';
    this.status = problem.status;
    this.title = problem.title;
    this.errors = problem.errors;
  }
}

const baseURL = import.meta.env.VITE_API_BASE_URL || '/api/v1';

// In-memory JWT access token only (never persisted to localStorage)
let accessTokenMemory: string | null = null;
let refreshHandler: (() => Promise<string | null>) | null = null;
let unauthorizedHandler: (() => void) | null = null;

export function setAccessToken(token: string | null): void {
  accessTokenMemory = token;
}

export function getAccessToken(): string | null {
  return accessTokenMemory;
}

export function registerAuthHandlers(handlers: {
  onRefresh: () => Promise<string | null>;
  onUnauthorized: () => void;
}): void {
  refreshHandler = handlers.onRefresh;
  unauthorizedHandler = handlers.onUnauthorized;
}

export function readCookie(name: string): string | null {
  if (typeof document === 'undefined') {
    return null;
  }
  const encodedName = `${encodeURIComponent(name)}=`;
  const parts = document.cookie.split(';');
  for (const part of parts) {
    const trimmed = part.trim();
    if (trimmed.startsWith(encodedName)) {
      return decodeURIComponent(trimmed.substring(encodedName.length));
    }
  }
  return null;
}

export function normalizeAxiosError(error: unknown): ApiClientError {
  if (axios.isAxiosError(error)) {
    const axiosError = error as AxiosError<Partial<ProblemDetailError>>;
    const status = axiosError.response?.status ?? 0;
    const data = axiosError.response?.data;

    if (data && typeof data === 'object' && typeof data.detail === 'string') {
      return new ApiClientError({
        status: data.status ?? status,
        title: data.title ?? 'Request Failed',
        detail: data.detail,
        instance: data.instance,
        errors: data.errors,
      });
    }

    const isGatewayFailure = status === 502 || status === 503 || status === 504;

    return new ApiClientError({
      status,
      title: status === 0 ? 'Network Error' : isGatewayFailure ? 'Backend Unavailable' : 'HTTP Error',
      detail:
        status === 0 || isGatewayFailure
          ? 'Unable to reach the SmartBiz backend API.'
          : axiosError.message || 'An unexpected error occurred.',
    });
  }

  return new ApiClientError({
    status: 0,
    title: 'Unknown Error',
    detail: error instanceof Error ? error.message : 'An unexpected error occurred.',
  });
}

export const apiClient: AxiosInstance = axios.create({
  baseURL,
  timeout: 45000,
  withCredentials: true,
  xsrfCookieName: 'XSRF-TOKEN',
  xsrfHeaderName: 'X-XSRF-TOKEN',
  headers: {
    'Content-Type': 'application/json',
  },
});

apiClient.interceptors.request.use((config) => {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    config.headers.set('X-Request-Id', crypto.randomUUID());
  }
  if (accessTokenMemory) {
    config.headers.set('Authorization', `Bearer ${accessTokenMemory}`);
  }
  const csrfToken = readCookie('XSRF-TOKEN');
  if (csrfToken && !config.headers.has('X-XSRF-TOKEN')) {
    config.headers.set('X-XSRF-TOKEN', csrfToken);
  }
  return config;
});

interface RetryableRequestConfig extends InternalAxiosRequestConfig {
  _retry?: boolean;
}

apiClient.interceptors.response.use(
  (response) => response,
  async (error: unknown) => {
    if (axios.isAxiosError(error) && error.response?.status === 401 && error.config) {
      const originalRequest = error.config as RetryableRequestConfig;
      const url = originalRequest.url ?? '';
      const isAuthLifecycleRoute =
        url.includes('/auth/login') ||
        url.includes('/auth/register') ||
        url.includes('/auth/refresh') ||
        url.includes('/auth/logout') ||
        url.includes('/auth/csrf');

      if (!isAuthLifecycleRoute) {
        if (!originalRequest._retry && refreshHandler) {
          originalRequest._retry = true;
          try {
            const newToken = await refreshHandler();
            if (newToken) {
              originalRequest.headers.set('Authorization', `Bearer ${newToken}`);
              return apiClient.request(originalRequest);
            }
          } catch {
            // Fall through to unauthorized handler
          }
        }
        unauthorizedHandler?.();
      }
    }

    return Promise.reject(normalizeAxiosError(error));
  },
);
