import { apiClient } from '../lib/apiClient';
import type { PageResponse } from './categoryService';
import type { InvoiceDto } from './billingService';

export interface CustomerDto {
  id: string;
  customerCode: string | null;
  name: string;
  email: string | null;
  phone: string | null;
  address: string | null;
  gstin: string | null;
  stateCode: string | null;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface CreateCustomerInput {
  name: string;
  email?: string;
  phone?: string;
  address?: string;
  gstin?: string;
  stateCode?: string;
  customerCode?: string;
}

export interface UpdateCustomerInput extends CreateCustomerInput {
  active?: boolean;
}

export interface ListCustomersParams {
  search?: string;
  active?: boolean;
  page?: number;
  size?: number;
}

export async function listCustomers(
  params: ListCustomersParams = {},
): Promise<PageResponse<CustomerDto>> {
  const { data } = await apiClient.get<PageResponse<CustomerDto>>('/customers', { params });
  return data;
}

export async function getCustomer(id: string): Promise<CustomerDto> {
  const { data } = await apiClient.get<CustomerDto>(`/customers/${id}`);
  return data;
}

export async function createCustomer(payload: CreateCustomerInput): Promise<CustomerDto> {
  const { data } = await apiClient.post<CustomerDto>('/customers', payload);
  return data;
}

export async function updateCustomer(
  id: string,
  payload: UpdateCustomerInput,
): Promise<CustomerDto> {
  const { data } = await apiClient.put<CustomerDto>(`/customers/${id}`, payload);
  return data;
}

export async function deactivateCustomer(id: string): Promise<CustomerDto> {
  const { data } = await apiClient.delete<CustomerDto>(`/customers/${id}`);
  return data;
}

export async function getCustomerInvoices(
  id: string,
  page = 0,
  size = 10,
): Promise<PageResponse<InvoiceDto>> {
  const { data } = await apiClient.get<PageResponse<InvoiceDto>>(
    `/customers/${id}/invoices`,
    { params: { page, size } },
  );
  return data;
}
