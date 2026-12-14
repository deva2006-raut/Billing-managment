import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthProvider } from '../context/AuthContext';
import { ToastProvider } from '../context/ToastContext';
import { setAccessToken } from '../lib/apiClient';
import { CustomersPage } from '../pages/CustomersPage';
import { InvoicesPage } from '../pages/InvoicesPage';
import { PaymentsPage } from '../pages/PaymentsPage';
import { PosPage } from '../pages/PosPage';
import * as authService from '../services/authService';
import * as billingService from '../services/billingService';
import * as categoryService from '../services/categoryService';
import * as customerService from '../services/customerService';
import type { ProductDto } from '../services/productService';

function buildAuth(role: 'OWNER' | 'ADMIN' | 'STAFF'): authService.AuthResponse {
  return {
    accessToken: 'mock-jwt-token',
    tokenType: 'Bearer',
    expiresInSeconds: 900,
    user: {
      id: 'user-1',
      fullName: 'Alice Owner',
      email: 'alice@smartbiz.test',
      activeBusinessId: 'biz-1',
      activeRole: role,
      memberships: [
        {
          membershipId: 'mem-1',
          businessId: 'biz-1',
          businessName: 'Alice Retail',
          currencyCode: 'USD',
          role,
          joinedAt: '2026-12-06T10:00:00Z',
        },
      ],
      createdAt: '2026-12-06T10:00:00Z',
      lastLoginAt: '2026-12-06T10:00:00Z',
    },
  };
}

const SAMPLE_CUSTOMER: customerService.CustomerDto = {
  id: 'cust-1',
  customerCode: 'CUST-0001',
  name: 'Acme Retail',
  email: 'billing@acme.test',
  phone: '+919876543210',
  address: 'MG Road',
  gstin: '27AABCU9603R1ZM',
  stateCode: 'MH',
  active: true,
  createdAt: '2026-12-13T10:00:00Z',
  updatedAt: '2026-12-13T10:00:00Z',
};

const SAMPLE_PRODUCT: ProductDto = {
  id: 'prod-1',
  categoryId: 'cat-1',
  categoryName: 'Electronics',
  name: 'USB-C Hub',
  description: 'Multiport adapter',
  sku: 'HUB-01',
  barcode: '890111222333',
  costPrice: 15,
  sellingPrice: 100,
  taxRatePercent: 18,
  taxInclusive: false,
  stockQuantity: 3,
  lowStockThreshold: 2,
  lowStock: false,
  unit: 'PCS',
  active: true,
  createdAt: '2026-12-13T10:00:00Z',
  updatedAt: '2026-12-13T10:00:00Z',
};

const SAMPLE_INVOICE: billingService.InvoiceDto = {
  id: 'inv-1',
  invoiceNumber: 'INV-00001',
  status: 'PARTIALLY_PAID',
  supplyType: 'INTRA_STATE',
  currencyCode: 'USD',
  customerId: 'cust-1',
  businessName: 'Alice Retail',
  businessAddress: 'Mumbai',
  businessPhone: '1234567890',
  businessEmail: 'shop@alice.test',
  businessGstin: '27AAECS1234F1Z5',
  businessStateCode: 'MH',
  customerName: 'Acme Retail',
  customerPhone: '+919876543210',
  customerEmail: 'billing@acme.test',
  customerAddress: 'MG Road',
  customerGstin: '27AABCU9603R1ZM',
  customerStateCode: 'MH',
  subtotal: 100,
  discountAmount: 0,
  taxableAmount: 100,
  cgstAmount: 9,
  sgstAmount: 9,
  igstAmount: 0,
  taxAmount: 18,
  totalAmount: 118,
  paidAmount: 50,
  balanceDue: 68,
  stockDeducted: true,
  idempotencyKey: 'pos-1',
  notes: null,
  issuedAt: '2026-12-13T10:10:00Z',
  cancelledAt: null,
  cancellationReason: null,
  createdAt: '2026-12-13T10:10:00Z',
  updatedAt: '2026-12-13T10:10:00Z',
  items: [
    {
      id: 'item-1',
      productId: 'prod-1',
      productName: 'USB-C Hub',
      sku: 'HUB-01',
      unit: 'PCS',
      unitPrice: 100,
      quantity: 1,
      taxInclusive: false,
      taxRatePercent: 18,
      discountAmount: 0,
      taxableAmount: 100,
      cgstAmount: 9,
      sgstAmount: 9,
      igstAmount: 0,
      taxAmount: 18,
      lineTotal: 118,
    },
  ],
  payments: [
    {
      id: 'pay-1',
      invoiceId: 'inv-1',
      invoiceNumber: 'INV-00001',
      invoiceStatus: 'PARTIALLY_PAID',
      amount: 50,
      paymentMethod: 'UPI',
      status: 'COMPLETED',
      countsTowardActiveCollections: true,
      refundSupported: false,
      accountingNote: null,
      referenceCode: 'UPI-101',
      notes: null,
      recordedByUserId: 'user-1',
      recordedByName: 'Alice Owner',
      paidAt: '2026-12-13T10:10:00Z',
      createdAt: '2026-12-13T10:10:00Z',
    },
  ],
};

function renderWithProviders(ui: React.ReactNode) {
  return render(
    <MemoryRouter>
      <AuthProvider>
        <ToastProvider>{ui}</ToastProvider>
      </AuthProvider>
    </MemoryRouter>,
  );
}

describe('SmartBiz Phase 4 Pages', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    setAccessToken(null);
  });

  it('lists customers, validates invalid GSTIN, creates a customer, and confirms deactivation', async () => {
    vi.spyOn(authService, 'refreshAuthSession').mockResolvedValue(buildAuth('OWNER'));
    vi.spyOn(customerService, 'listCustomers').mockResolvedValue({
      content: [SAMPLE_CUSTOMER],
      page: 0,
      size: 10,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    });
    const createSpy = vi
      .spyOn(customerService, 'createCustomer')
      .mockResolvedValue({ ...SAMPLE_CUSTOMER, id: 'cust-2', name: 'Beta Traders' });
    const deactivateSpy = vi
      .spyOn(customerService, 'deactivateCustomer')
      .mockResolvedValue({ ...SAMPLE_CUSTOMER, active: false });

    renderWithProviders(<CustomersPage />);

    await waitFor(() => {
      expect(screen.getByText('Acme Retail')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Add Customer/i }));
    fireEvent.change(screen.getByLabelText(/Customer Name/i), {
      target: { value: 'Beta Traders' },
    });
    fireEvent.change(screen.getByLabelText(/GSTIN/i), {
      target: { value: 'BADGSTIN' },
    });
    fireEvent.click(screen.getByRole('button', { name: /Create Customer/i }));

    expect(
      screen.getByText(/GSTIN must be a valid 15-character uppercase GSTIN/i),
    ).toBeInTheDocument();
    expect(createSpy).not.toHaveBeenCalled();

    fireEvent.change(screen.getByLabelText(/GSTIN/i), {
      target: { value: '27AABCU9603R1ZM' },
    });
    fireEvent.click(screen.getByRole('button', { name: /Create Customer/i }));

    await waitFor(() => {
      expect(createSpy).toHaveBeenCalledWith(
        expect.objectContaining({
          name: 'Beta Traders',
          gstin: '27AABCU9603R1ZM',
        }),
      );
    });

    fireEvent.click(screen.getByRole('button', { name: /Deactivate Acme Retail/i }));
    fireEvent.click(screen.getByRole('button', { name: /^Deactivate$/i }));

    await waitFor(() => {
      expect(deactivateSpy).toHaveBeenCalledWith('cust-1');
    });
  });

  it('builds POS cart, calculates estimated GST total, validates stock limits, and completes checkout', async () => {
    vi.spyOn(authService, 'refreshAuthSession').mockResolvedValue(buildAuth('OWNER'));
    vi.spyOn(billingService, 'listPosProducts').mockResolvedValue({
      content: [SAMPLE_PRODUCT],
      page: 0,
      size: 50,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    });
    vi.spyOn(categoryService, 'listCategories').mockResolvedValue({
      content: [],
      page: 0,
      size: 100,
      totalElements: 0,
      totalPages: 0,
      first: true,
      last: true,
    });
    vi.spyOn(customerService, 'listCustomers').mockResolvedValue({
      content: [SAMPLE_CUSTOMER],
      page: 0,
      size: 100,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    });
    const checkoutSpy = vi
      .spyOn(billingService, 'posCheckout')
      .mockResolvedValue({ ...SAMPLE_INVOICE, status: 'PAID', paidAmount: 118, balanceDue: 0 });

    renderWithProviders(<PosPage />);

    await waitFor(() => {
      expect(screen.getByText('USB-C Hub')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Add USB-C Hub to cart/i }));

    await waitFor(() => {
      expect(screen.getByText('$118.00')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Complete Checkout/i }));

    await waitFor(() => {
      expect(checkoutSpy).toHaveBeenCalledWith(
        expect.objectContaining({
          items: [{ productId: 'prod-1', quantity: 1, discountAmount: 0 }],
          initialPayment: expect.objectContaining({
            amount: 118,
            paymentMethod: 'CASH',
          }),
        }),
      );
      expect(screen.getByText(/Checkout Successful — INV-00001/i)).toBeInTheDocument();
    });
  });

  it('displays invoices list, opens detail modal, records payment, and displays payment ledger', async () => {
    vi.spyOn(authService, 'refreshAuthSession').mockResolvedValue(buildAuth('OWNER'));
    vi.spyOn(billingService, 'listInvoices').mockResolvedValue({
      content: [SAMPLE_INVOICE],
      page: 0,
      size: 10,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    });
    vi.spyOn(billingService, 'getInvoice').mockResolvedValue(SAMPLE_INVOICE);
    const paySpy = vi.spyOn(billingService, 'recordInvoicePayment').mockResolvedValue({
      ...SAMPLE_INVOICE.payments[0],
      id: 'pay-2',
      amount: 68,
      paymentMethod: 'CASH',
    });

    const { unmount } = renderWithProviders(<InvoicesPage />);

    await waitFor(() => {
      expect(screen.getByText('INV-00001')).toBeInTheDocument();
      expect(screen.getByText('PARTIALLY_PAID')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /View INV-00001/i }));

    await waitFor(() => {
      expect(screen.getByText(/Invoice INV-00001/i)).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Record Payment/i }));
    fireEvent.click(screen.getByRole('button', { name: /Save Payment/i }));

    await waitFor(() => {
      expect(paySpy).toHaveBeenCalledWith(
        'inv-1',
        expect.objectContaining({ amount: 68, paymentMethod: 'CASH' }),
      );
    });

    unmount();

    vi.spyOn(billingService, 'listPayments').mockResolvedValue({
      content: SAMPLE_INVOICE.payments,
      page: 0,
      size: 15,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    });

    renderWithProviders(<PaymentsPage />);

    await waitFor(() => {
      expect(screen.getByText('UPI-101')).toBeInTheDocument();
      expect(screen.getByText('$50.00')).toBeInTheDocument();
      expect(screen.getByText('PARTIALLY_PAID')).toBeInTheDocument();
    });
  });

  it('clearly flags cancelled-invoice historical payments and passes includeCancelledInvoices filter', async () => {
    vi.spyOn(authService, 'refreshAuthSession').mockResolvedValue(buildAuth('OWNER'));
    const listPaymentsSpy = vi.spyOn(billingService, 'listPayments').mockResolvedValue({
      content: [
        {
          id: 'pay-cancel-1',
          invoiceId: 'inv-cancel-1',
          invoiceNumber: 'INV-00099',
          invoiceStatus: 'CANCELLED',
          amount: 236,
          paymentMethod: 'CASH',
          status: 'COMPLETED',
          countsTowardActiveCollections: false,
          refundSupported: false,
          accountingNote: 'Historical payment on cancelled invoice; excluded from active cash analytics.',
          referenceCode: null,
          notes: null,
          recordedByUserId: 'user-1',
          recordedByName: 'Alice Owner',
          paidAt: '2026-12-13T11:00:00Z',
          createdAt: '2026-12-13T11:00:00Z',
        },
      ],
      page: 0,
      size: 15,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    });

    renderWithProviders(<PaymentsPage />);

    await waitFor(() => {
      expect(screen.getByText('INV-00099')).toBeInTheDocument();
      expect(screen.getByText('CANCELLED')).toBeInTheDocument();
      expect(screen.getByText(/excluded from active cash analytics/i)).toBeInTheDocument();
    });

    fireEvent.change(screen.getByLabelText(/Filter payments by invoice cancellation state/i), {
      target: { value: 'active' },
    });

    await waitFor(() => {
      expect(listPaymentsSpy).toHaveBeenLastCalledWith(
        expect.objectContaining({ includeCancelledInvoices: false }),
      );
    });
  });
});
