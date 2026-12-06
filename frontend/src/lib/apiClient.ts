import axios, { AxiosError, AxiosInstance } from 'axios';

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
  timeout: 10000,
  headers: {
    'Content-Type': 'application/json',
  },
});

apiClient.interceptors.request.use((config) => {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    config.headers.set('X-Request-Id', crypto.randomUUID());
  }
  return config;
});

apiClient.interceptors.response.use(
  (response) => response,
  (error: unknown) => Promise.reject(normalizeAxiosError(error)),
);
