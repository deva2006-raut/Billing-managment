import { apiClient } from '../lib/apiClient';
import type { PageResponse } from './categoryService';

export type ExpenseStatus = 'ACTIVE' | 'CANCELLED';

export interface ExpenseDto {
  id: string;
  category: string;
  title: string;
  amount: number;
  incurredOn: string;
  notes: string | null;
  status: ExpenseStatus;
  recordedByUserId: string;
  recordedByName: string | null;
  cancelledAt: string | null;
  cancelledByUserId: string | null;
  cancellationReason: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface CreateExpenseInput {
  category: string;
  title: string;
  amount: number;
  incurredOn: string;
  notes?: string;
}

export interface ListExpensesParams {
  search?: string;
  category?: string;
  status?: ExpenseStatus | '';
  from?: string;
  to?: string;
  page?: number;
  size?: number;
}

export async function listExpenses(
  params: ListExpensesParams = {},
): Promise<PageResponse<ExpenseDto>> {
  const cleanParams = Object.fromEntries(
    Object.entries(params).filter(([, value]) => value !== '' && value !== undefined),
  );
  const { data } = await apiClient.get<PageResponse<ExpenseDto>>('/expenses', {
    params: cleanParams,
  });
  return data;
}

export async function createExpense(payload: CreateExpenseInput): Promise<ExpenseDto> {
  const { data } = await apiClient.post<ExpenseDto>('/expenses', payload);
  return data;
}

export async function updateExpense(
  id: string,
  payload: CreateExpenseInput,
): Promise<ExpenseDto> {
  const { data } = await apiClient.put<ExpenseDto>(`/expenses/${id}`, payload);
  return data;
}

export async function cancelExpense(id: string, reason: string): Promise<ExpenseDto> {
  const { data } = await apiClient.post<ExpenseDto>(`/expenses/${id}/cancel`, { reason });
  return data;
}
