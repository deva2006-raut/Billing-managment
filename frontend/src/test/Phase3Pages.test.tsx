import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthProvider } from '../context/AuthContext';
import { ToastProvider } from '../context/ToastContext';
import { setAccessToken } from '../lib/apiClient';
import { CategoriesPage } from '../pages/CategoriesPage';
import { InventoryPage } from '../pages/InventoryPage';
import { ProductsPage } from '../pages/ProductsPage';
import * as authService from '../services/authService';
import * as categoryService from '../services/categoryService';
import * as inventoryService from '../services/inventoryService';
import * as productService from '../services/productService';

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

const SAMPLE_CATEGORY: categoryService.CategoryDto = {
  id: 'cat-1',
  name: 'Beverages',
  description: 'Coffee and tea',
  active: true,
  createdAt: '2026-12-10T10:00:00Z',
  updatedAt: '2026-12-10T10:00:00Z',
};

const SAMPLE_PRODUCT: productService.ProductDto = {
  id: 'prod-1',
  categoryId: 'cat-1',
  categoryName: 'Beverages',
  name: 'Espresso Beans',
  description: '1kg roasted beans',
  sku: 'COF-001',
  barcode: '890123456001',
  costPrice: 12.5,
  sellingPrice: 24.0,
  stockQuantity: 4,
  lowStockThreshold: 5,
  lowStock: true,
  unit: 'bag',
  active: true,
  createdAt: '2026-12-10T10:00:00Z',
  updatedAt: '2026-12-10T10:00:00Z',
};

const SAMPLE_TX: inventoryService.InventoryTransactionDto = {
  id: 'tx-1',
  productId: 'prod-1',
  productName: 'Espresso Beans',
  productSku: 'COF-001',
  transactionType: 'STOCK_IN',
  quantity: 10,
  quantityDelta: 10,
  previousQuantity: 0,
  newQuantity: 10,
  reason: 'Opening purchase',
  referenceType: null,
  referenceId: null,
  createdBy: 'user-1',
  createdByName: 'Alice Owner',
  createdAt: '2026-12-10T10:05:00Z',
};

function renderWithProviders(ui: React.ReactNode, initialRoute = '/') {
  return render(
    <MemoryRouter initialEntries={[initialRoute]}>
      <AuthProvider>
        <ToastProvider>{ui}</ToastProvider>
      </AuthProvider>
    </MemoryRouter>,
  );
}

describe('SmartBiz Phase 3 Pages', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    setAccessToken(null);
  });

  it('loads categories, validates empty name, creates a category, and confirms deactivation', async () => {
    vi.spyOn(authService, 'refreshAuthSession').mockResolvedValue(buildAuth('OWNER'));
    const listSpy = vi.spyOn(categoryService, 'listCategories').mockResolvedValue({
      content: [SAMPLE_CATEGORY],
      page: 0,
      size: 10,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    });
    const createSpy = vi
      .spyOn(categoryService, 'createCategory')
      .mockResolvedValue({ ...SAMPLE_CATEGORY, id: 'cat-2', name: 'Snacks' });
    const deactivateSpy = vi
      .spyOn(categoryService, 'deactivateCategory')
      .mockResolvedValue({ ...SAMPLE_CATEGORY, active: false });

    renderWithProviders(<CategoriesPage />);

    await waitFor(() => {
      expect(screen.getByText('Beverages')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Add Category/i }));
    fireEvent.click(screen.getByRole('button', { name: /Create Category/i }));

    expect(
      screen.getByText('Category name must be between 2 and 100 characters.'),
    ).toBeInTheDocument();
    expect(createSpy).not.toHaveBeenCalled();

    fireEvent.change(screen.getByLabelText(/Category Name/i), {
      target: { value: 'Snacks' },
    });
    fireEvent.click(screen.getByRole('button', { name: /Create Category/i }));

    await waitFor(() => {
      expect(createSpy).toHaveBeenCalledWith({
        name: 'Snacks',
        description: undefined,
      });
    });

    fireEvent.click(screen.getByRole('button', { name: /Deactivate Beverages/i }));
    expect(screen.getByText(/Deactivate category/i)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /^Deactivate$/i }));

    await waitFor(() => {
      expect(deactivateSpy).toHaveBeenCalledWith('cat-1');
    });

    fireEvent.change(screen.getByLabelText(/Search categories/i), {
      target: { value: 'Tea' },
    });
    fireEvent.click(screen.getByRole('button', { name: /^Apply$/i }));

    await waitFor(() => {
      expect(listSpy).toHaveBeenCalledWith(
        expect.objectContaining({ search: 'Tea', page: 0 }),
      );
    });
  });

  it('shows error retry state on CategoriesPage when API fails', async () => {
    vi.spyOn(authService, 'refreshAuthSession').mockResolvedValue(buildAuth('OWNER'));
    vi.spyOn(categoryService, 'listCategories').mockRejectedValue(
      new Error('Database unavailable'),
    );

    renderWithProviders(<CategoriesPage />);

    await waitFor(() => {
      expect(screen.getByText('Database unavailable')).toBeInTheDocument();
    });
    expect(screen.getByRole('button', { name: /Retry/i })).toBeInTheDocument();
  });

  it('renders products, validates negative selling price, creates product, and enforces STAFF read-only view', async () => {
    vi.spyOn(authService, 'refreshAuthSession').mockResolvedValue(buildAuth('ADMIN'));
    vi.spyOn(productService, 'listProducts').mockResolvedValue({
      content: [SAMPLE_PRODUCT],
      page: 0,
      size: 10,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    });
    vi.spyOn(categoryService, 'listCategories').mockResolvedValue({
      content: [SAMPLE_CATEGORY],
      page: 0,
      size: 100,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    });
    const createProductSpy = vi
      .spyOn(productService, 'createProduct')
      .mockResolvedValue({ ...SAMPLE_PRODUCT, id: 'prod-2', name: 'Matcha' });

    const { unmount } = renderWithProviders(<ProductsPage />);

    await waitFor(() => {
      expect(screen.getByText('Espresso Beans')).toBeInTheDocument();
      expect(screen.getByText('Low')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Add Product/i }));
    fireEvent.change(screen.getByLabelText(/Product Name/i), {
      target: { value: 'Matcha' },
    });
    fireEvent.change(screen.getByLabelText(/^SKU/i), {
      target: { value: 'TEA-001' },
    });
    fireEvent.change(screen.getByLabelText(/Selling Price/i), {
      target: { value: '-5' },
    });
    fireEvent.click(screen.getByRole('button', { name: /Create Product/i }));

    expect(
      screen.getByText('Selling price must be a non-negative number.'),
    ).toBeInTheDocument();
    expect(createProductSpy).not.toHaveBeenCalled();

    fireEvent.change(screen.getByLabelText(/Selling Price/i), {
      target: { value: '19.50' },
    });
    fireEvent.click(screen.getByRole('button', { name: /Create Product/i }));

    await waitFor(() => {
      expect(createProductSpy).toHaveBeenCalledWith(
        expect.objectContaining({
          name: 'Matcha',
          sku: 'TEA-001',
          sellingPrice: 19.5,
        }),
      );
    });

    unmount();

    vi.spyOn(authService, 'refreshAuthSession').mockResolvedValue(buildAuth('STAFF'));
    renderWithProviders(<ProductsPage />);

    await waitFor(() => {
      expect(screen.getByText('Read-only (Staff)')).toBeInTheDocument();
    });
    expect(screen.queryByRole('button', { name: /Add Product/i })).not.toBeInTheDocument();
  });

  it('displays inventory overview, blocks invalid stock-out over balance, and submits stock-in', async () => {
    vi.spyOn(authService, 'refreshAuthSession').mockResolvedValue(buildAuth('OWNER'));
    vi.spyOn(categoryService, 'listCategories').mockResolvedValue({
      content: [SAMPLE_CATEGORY],
      page: 0,
      size: 100,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    });
    vi.spyOn(productService, 'listProducts').mockResolvedValue({
      content: [SAMPLE_PRODUCT],
      page: 0,
      size: 100,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    });
    vi.spyOn(inventoryService, 'getInventoryOverview').mockResolvedValue({
      totalActiveProducts: 1,
      lowStockCount: 1,
      outOfStockCount: 0,
      totalUnitsOnHand: 4,
      totalSellingValue: 96,
      totalCostValue: 50,
      products: {
        content: [SAMPLE_PRODUCT],
        page: 0,
        size: 10,
        totalElements: 1,
        totalPages: 1,
        first: true,
        last: true,
      },
    });
    vi.spyOn(inventoryService, 'listInventoryTransactions').mockResolvedValue({
      content: [SAMPLE_TX],
      page: 0,
      size: 10,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    });
    const stockInSpy = vi
      .spyOn(inventoryService, 'recordStockIn')
      .mockResolvedValue(SAMPLE_TX);
    const stockOutSpy = vi.spyOn(inventoryService, 'recordStockOut');

    renderWithProviders(<InventoryPage />);

    await waitFor(() => {
      expect(screen.getByText('Inventory & Stock Ledger')).toBeInTheDocument();
      expect(screen.getByText('$96.00')).toBeInTheDocument();
      expect(screen.getByText('Opening purchase')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Stock Out/i }));
    fireEvent.change(screen.getByLabelText(/Quantity to Remove/i), {
      target: { value: '10' },
    });
    fireEvent.change(screen.getByLabelText(/Reason/i), {
      target: { value: 'Customer fulfillment' },
    });
    fireEvent.click(screen.getByRole('button', { name: /Confirm Stock Out/i }));

    expect(
      screen.getByText('Insufficient stock: only 4 bag available.'),
    ).toBeInTheDocument();
    expect(stockOutSpy).not.toHaveBeenCalled();

    fireEvent.click(screen.getByRole('button', { name: /^Cancel$/i }));

    fireEvent.click(screen.getByRole('button', { name: /^Stock In$/i }));
    fireEvent.change(screen.getByLabelText(/Quantity to Add/i), {
      target: { value: '6' },
    });
    fireEvent.change(screen.getByLabelText(/Reason/i), {
      target: { value: 'Supplier PO-99' },
    });
    fireEvent.click(screen.getByRole('button', { name: /Confirm Stock In/i }));

    await waitFor(() => {
      expect(stockInSpy).toHaveBeenCalledWith({
        productId: 'prod-1',
        quantity: 6,
        reason: 'Supplier PO-99',
      });
    });
  });
});
