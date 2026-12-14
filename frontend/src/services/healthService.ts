import { apiClient } from '../lib/apiClient';

export interface BackendHealth {
  status: string;
  service: string;
  version: string;
  database: string;
  timestamp: string;
}

export async function fetchBackendHealth(): Promise<BackendHealth> {
  const response = await apiClient.get<BackendHealth>('/health');
  return response.data;
}
