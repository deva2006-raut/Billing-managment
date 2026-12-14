import { apiClient } from '../lib/apiClient';

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  first: boolean;
  last: boolean;
}

export interface CategoryDto {
  id: string;
  name: string;
  description: string | null;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface CreateCategoryInput {
  name: string;
  description?: string;
}

export interface UpdateCategoryInput {
  name: string;
  description?: string;
  active?: boolean;
}

export interface ListCategoriesParams {
  search?: string;
  active?: boolean;
  page?: number;
  size?: number;
}

export async function listCategories(
  params: ListCategoriesParams = {},
): Promise<PageResponse<CategoryDto>> {
  const { data } = await apiClient.get<PageResponse<CategoryDto>>('/categories', { params });
  return data;
}

export async function getCategory(id: string): Promise<CategoryDto> {
  const { data } = await apiClient.get<CategoryDto>(`/categories/${id}`);
  return data;
}

export async function createCategory(payload: CreateCategoryInput): Promise<CategoryDto> {
  const { data } = await apiClient.post<CategoryDto>('/categories', payload);
  return data;
}

export async function updateCategory(
  id: string,
  payload: UpdateCategoryInput,
): Promise<CategoryDto> {
  const { data } = await apiClient.put<CategoryDto>(`/categories/${id}`, payload);
  return data;
}

export async function deactivateCategory(id: string): Promise<CategoryDto> {
  const { data } = await apiClient.delete<CategoryDto>(`/categories/${id}`);
  return data;
}
