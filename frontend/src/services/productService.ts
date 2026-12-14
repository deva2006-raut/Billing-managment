import { apiClient } from '../lib/apiClient';
import type { PageResponse } from './categoryService';

export interface ProductDto {
  id: string;
  categoryId: string | null;
  categoryName: string | null;
  name: string;
  description: string | null;
  sku: string;
  barcode: string | null;
  costPrice: number | null;
  sellingPrice: number;
  taxRatePercent?: number;
  taxInclusive?: boolean;
  stockQuantity: number;
  lowStockThreshold: number;
  lowStock: boolean;
  unit: string;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface CreateProductInput {
  categoryId?: string | null;
  name: string;
  description?: string;
  sku: string;
  barcode?: string;
  costPrice?: number;
  sellingPrice: number;
  taxRatePercent?: number;
  taxInclusive?: boolean;
  stockQuantity?: number;
  lowStockThreshold?: number;
  unit?: string;
}

export interface UpdateProductInput {
  categoryId?: string | null;
  name: string;
  description?: string;
  sku: string;
  barcode?: string;
  costPrice?: number;
  sellingPrice: number;
  taxRatePercent?: number;
  taxInclusive?: boolean;
  lowStockThreshold?: number;
  unit?: string;
  active?: boolean;
}

export interface ListProductsParams {
  search?: string;
  categoryId?: string;
  active?: boolean;
  lowStockOnly?: boolean;
  page?: number;
  size?: number;
  sortBy?: 'name' | 'sellingPrice' | 'stockQuantity' | 'createdAt';
  sortDir?: 'asc' | 'desc';
}

export async function listProducts(
  params: ListProductsParams = {},
): Promise<PageResponse<ProductDto>> {
  const { data } = await apiClient.get<PageResponse<ProductDto>>('/products', { params });
  return data;
}

export async function getProduct(id: string): Promise<ProductDto> {
  const { data } = await apiClient.get<ProductDto>(`/products/${id}`);
  return data;
}

export async function createProduct(payload: CreateProductInput): Promise<ProductDto> {
  const { data } = await apiClient.post<ProductDto>('/products', payload);
  return data;
}

export async function updateProduct(id: string, payload: UpdateProductInput): Promise<ProductDto> {
  const { data } = await apiClient.put<ProductDto>(`/products/${id}`, payload);
  return data;
}

export async function deactivateProduct(id: string): Promise<ProductDto> {
  const { data } = await apiClient.delete<ProductDto>(`/products/${id}`);
  return data;
}
