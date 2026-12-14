import { apiClient } from '../lib/apiClient';
import type { PageResponse } from './categoryService';
import type { ProductDto } from './productService';

export type InvoiceStatus =
  | 'DRAFT'
  | 'ISSUED'
  | 'PARTIALLY_PAID'
  | 'PAID'
  | 'CANCELLED'
  | 'VOID';

export type SupplyType = 'INTRA_STATE' | 'INTER_STATE';

export type PaymentMethod = 'CASH' | 'UPI' | 'CARD' | 'BANK_TRANSFER';

export type PaymentStatus = 'COMPLETED' | 'PENDING' | 'FAILED' | 'REFUNDED';

export interface InvoiceItemDto {
  id: string;
  productId: string;
  productName: string;
  sku: string | null;
  unit: string | null;
  unitPrice: number;
  costPriceSnapshot?: number | null;
  quantity: number;
  taxInclusive: boolean;
  taxRatePercent: number;
  discountAmount: number;
  taxableAmount: number;
  cgstAmount: number;
  sgstAmount: number;
  igstAmount: number;
  taxAmount: number;
  lineTotal: number;
}

export interface PaymentDto {
  id: string;
  invoiceId: string;
  invoiceNumber: string;
  invoiceStatus?: InvoiceStatus | null;
  amount: number;
  paymentMethod: PaymentMethod;
  status: PaymentStatus;
  countsTowardActiveCollections?: boolean;
  refundSupported?: boolean;
  accountingNote?: string | null;
  referenceCode: string | null;
  notes: string | null;
  recordedByUserId: string;
  recordedByName: string | null;
  paidAt: string;
  createdAt: string;
}

export interface InvoiceDto {
  id: string;
  invoiceNumber: string;
  status: InvoiceStatus;
  supplyType: SupplyType;
  currencyCode: string;
  customerId: string | null;
  businessName: string | null;
  businessAddress: string | null;
  businessPhone: string | null;
  businessEmail: string | null;
  businessGstin: string | null;
  businessStateCode: string | null;
  customerName: string | null;
  customerPhone: string | null;
  customerEmail: string | null;
  customerAddress: string | null;
  customerGstin: string | null;
  customerStateCode: string | null;
  subtotal: number;
  discountAmount: number;
  taxableAmount: number;
  cgstAmount: number;
  sgstAmount: number;
  igstAmount: number;
  taxAmount: number;
  totalAmount: number;
  paidAmount: number;
  balanceDue: number;
  stockDeducted: boolean;
  idempotencyKey: string | null;
  notes: string | null;
  issuedAt: string;
  cancelledAt: string | null;
  cancellationReason: string | null;
  createdAt: string;
  updatedAt: string;
  items: InvoiceItemDto[];
  payments: PaymentDto[];
}

export interface CheckoutLineItemInput {
  productId: string;
  quantity: number;
  discountAmount?: number;
}

export interface InitialPaymentInput {
  amount: number;
  paymentMethod: PaymentMethod;
  referenceCode?: string;
  notes?: string;
}

export interface CheckoutInput {
  customerId?: string | null;
  items: CheckoutLineItemInput[];
  discountAmount?: number;
  supplyStateCode?: string;
  idempotencyKey?: string;
  status?: InvoiceStatus;
  notes?: string;
  initialPayment?: InitialPaymentInput;
}

export interface RecordPaymentInput {
  amount: number;
  paymentMethod: PaymentMethod;
  referenceCode?: string;
  notes?: string;
}

export interface ListInvoicesParams {
  search?: string;
  status?: InvoiceStatus | '';
  customerId?: string;
  from?: string;
  to?: string;
  page?: number;
  size?: number;
}

export interface ListPaymentsParams {
  invoiceId?: string;
  method?: PaymentMethod | '';
  invoiceStatus?: InvoiceStatus | '';
  includeCancelledInvoices?: boolean;
  from?: string;
  to?: string;
  page?: number;
  size?: number;
}

export async function listPosProducts(params: {
  search?: string;
  categoryId?: string;
  page?: number;
  size?: number;
} = {}): Promise<PageResponse<ProductDto>> {
  const { data } = await apiClient.get<PageResponse<ProductDto>>('/pos/products', { params });
  return data;
}

export async function posCheckout(payload: CheckoutInput): Promise<InvoiceDto> {
  const { data } = await apiClient.post<InvoiceDto>('/pos/checkout', payload);
  return data;
}

export async function listInvoices(
  params: ListInvoicesParams = {},
): Promise<PageResponse<InvoiceDto>> {
  const cleanParams = Object.fromEntries(
    Object.entries(params).filter(([, value]) => value !== '' && value !== undefined),
  );
  const { data } = await apiClient.get<PageResponse<InvoiceDto>>('/invoices', {
    params: cleanParams,
  });
  return data;
}

export async function createInvoice(payload: CheckoutInput): Promise<InvoiceDto> {
  const { data } = await apiClient.post<InvoiceDto>('/invoices', payload);
  return data;
}

export async function getInvoice(id: string): Promise<InvoiceDto> {
  const { data } = await apiClient.get<InvoiceDto>(`/invoices/${id}`);
  return data;
}

export async function issueInvoice(id: string): Promise<InvoiceDto> {
  const { data } = await apiClient.post<InvoiceDto>(`/invoices/${id}/issue`);
  return data;
}

export async function cancelInvoice(id: string, reason: string): Promise<InvoiceDto> {
  const { data } = await apiClient.post<InvoiceDto>(`/invoices/${id}/cancel`, { reason });
  return data;
}

export async function downloadInvoicePdf(id: string, invoiceNumber: string): Promise<void> {
  const response = await apiClient.get<Blob>(`/invoices/${id}/pdf`, {
    responseType: 'blob',
  });
  const blobUrl = window.URL.createObjectURL(
    new Blob([response.data], { type: 'application/pdf' }),
  );
  const anchor = document.createElement('a');
  anchor.href = blobUrl;
  anchor.download = `${invoiceNumber}.pdf`;
  document.body.appendChild(anchor);
  anchor.click();
  anchor.remove();
  window.setTimeout(() => window.URL.revokeObjectURL(blobUrl), 1000);
}

export async function recordInvoicePayment(
  invoiceId: string,
  payload: RecordPaymentInput,
): Promise<PaymentDto> {
  const { data } = await apiClient.post<PaymentDto>(
    `/invoices/${invoiceId}/payments`,
    payload,
  );
  return data;
}

export async function listPayments(
  params: ListPaymentsParams = {},
): Promise<PageResponse<PaymentDto>> {
  const cleanParams = Object.fromEntries(
    Object.entries(params).filter(([, value]) => value !== '' && value !== undefined),
  );
  const { data } = await apiClient.get<PageResponse<PaymentDto>>('/payments', {
    params: cleanParams,
  });
  return data;
}
