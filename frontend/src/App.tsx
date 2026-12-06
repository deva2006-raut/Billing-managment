import { BarChart3, FileText, Package, Settings, ShoppingCart, Sparkles } from 'lucide-react';
import { Route, Routes } from 'react-router-dom';
import { AppShell } from './components/layout/AppShell';
import { DashboardPage } from './pages/DashboardPage';
import { ModulePlaceholderPage } from './pages/ModulePlaceholderPage';
import { NotFoundPage } from './pages/NotFoundPage';

export function App() {
  return (
    <AppShell>
      {(healthCtx) => (
        <Routes>
          <Route path="/" element={<DashboardPage healthCtx={healthCtx} />} />
          <Route
            path="/products"
            element={
              <ModulePlaceholderPage
                title="Products & Inventory"
                subtitle="Catalog management, SKU tracking, and stock movement ledger"
                phaseLabel="Planned: Phase 2"
                description="Product CRUD, stock adjustments, and edit-mode fixes will be implemented after Phase 1 sign-off."
                icon={<Package className="h-6 w-6" />}
              />
            }
          />
          <Route
            path="/sales"
            element={
              <ModulePlaceholderPage
                title="Sales & POS"
                subtitle="Multi-item checkout with transactional inventory locking"
                phaseLabel="Planned: Phase 3"
                description="Multi-line sales cart, tax/discount computation, and atomic PostgreSQL billing will arrive in Phase 3."
                icon={<ShoppingCart className="h-6 w-6" />}
              />
            }
          />
          <Route
            path="/invoices"
            element={
              <ModulePlaceholderPage
                title="Bills & Invoices"
                subtitle="Immutable invoice snapshots and server-generated PDF exports"
                phaseLabel="Planned: Phase 3"
                description="Sequential invoice numbering and server-rendered PDF downloads will be added alongside Sales."
                icon={<FileText className="h-6 w-6" />}
              />
            }
          />
          <Route
            path="/reports"
            element={
              <ModulePlaceholderPage
                title="Reports & Analytics"
                subtitle="Authoritative date-range revenue and product performance reports"
                phaseLabel="Planned: Phase 4"
                description="Unified backend revenue reporting and CSV exports will be enabled in Phase 4."
                icon={<BarChart3 className="h-6 w-6" />}
              />
            }
          />
          <Route
            path="/ai-insights"
            element={
              <ModulePlaceholderPage
                title="AI Insights"
                subtitle="Demand forecasting, smart reorder alerts, and anomaly detection"
                phaseLabel="Planned: Phase 5"
                description="FastAPI forecasting models and the grounded AI Business Assistant will connect here in Phase 5."
                icon={<Sparkles className="h-6 w-6" />}
              />
            }
          />
          <Route
            path="/settings"
            element={
              <ModulePlaceholderPage
                title="Workspace Settings"
                subtitle="Business profile, currency, tax configuration, and authentication"
                phaseLabel="Planned: Phase 2"
                description="Spring Security + JWT authentication and business configuration endpoints will be wired in Phase 2."
                icon={<Settings className="h-6 w-6" />}
              />
            }
          />
          <Route path="*" element={<NotFoundPage />} />
        </Routes>
      )}
    </AppShell>
  );
}

export default App;
