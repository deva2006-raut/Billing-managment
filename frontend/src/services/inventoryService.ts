import { apiClient } from '../lib/apiClient';
import type { PageResponse } from './categoryService';
import type { ProductDto } from './productService';

export type InventoryTransactionType =
  | 'STOCK_IN'
  | 'STOCK_OUT'
  | 'ADJUSTMENT'
  | 'INITIAL'
  | 'RESTOCK'
  | 'SALE'
  | 'RETURN';

export interface InventoryTransactionDto {
  id: string;
  productId: string;
  productName: string;
  productSku: string;
  transactionType: InventoryTransactionType;
  quantity: number;
  quantityDelta: number;
  previousQuantity: number;
  newQuantity: number;
  reason: string;
  referenceType: string | null;
  referenceId: string | null;
  createdBy: string | null;
  createdByName: string | null;
  createdAt: string;
}

export interface InventoryOverviewDto {
  totalActiveProducts: number;
  lowStockCount: number;
  outOfStockCount: number;
  totalUnitsOnHand: number;
  totalSellingValue: number;
  totalCostValue: number | null;
  products: PageResponse<ProductDto>;
}

export interface ListInventoryParams {
  search?: string;
  categoryId?: string;
  lowStockOnly?: boolean;
  page?: number;
  size?: number;
  sortBy?: 'name' | 'stockQuantity' | 'sellingPrice' | 'createdAt';
  sortDir?: 'asc' | 'desc';
}

export interface ListInventoryTransactionsParams {
  productId?: string;
  type?: InventoryTransactionType | '';
  from?: string;
  to?: string;
  page?: number;
  size?: number;
}

export interface StockMovementInput {
  productId: string;
  quantity: number;
  reason: string;
  referenceType?: string;
  referenceId?: string;
}

export interface StockAdjustmentInput {
  productId: string;
  newQuantity: number;
  reason: string;
  referenceType?: string;
  referenceId?: string;
}

export async function getInventoryOverview(
  params: ListInventoryParams = {},
): Promise<InventoryOverviewDto> {
  const { data } = await apiClient.get<InventoryOverviewDto>('/inventory', { params });
  return data;
}

export async function listInventoryTransactions(
  params: ListInventoryTransactionsParams = {},
): Promise<PageResponse<InventoryTransactionDto>> {
  const cleanParams = Object.fromEntries(
    Object.entries(params).filter(([, value]) => value !== '' && value !== undefined),
  );
  const { data } = await apiClient.get<PageResponse<InventoryTransactionDto>>(
    '/inventory/transactions',
    { params: cleanParams },
  );
  return data;
}

export async function recordStockIn(
  payload: StockMovementInput,
): Promise<InventoryTransactionDto> {
  const { data } = await apiClient.post<InventoryTransactionDto>('/inventory/stock-in', payload);
  return data;
}

export async function recordStockOut(
  payload: StockMovementInput,
): Promise<InventoryTransactionDto> {
  const { data } = await apiClient.post<InventoryTransactionDto>('/inventory/stock-out', payload);
  return data;
}

export async function recordStockAdjustment(
  payload: StockAdjustmentInput,
): Promise<InventoryTransactionDto> {
  const { data } = await apiClient.post<InventoryTransactionDto>(
    '/inventory/adjustments',
    payload,
  );
  return data;
}
