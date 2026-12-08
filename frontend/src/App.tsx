import { BarChart3, FileText, Package, ShoppingCart, Sparkles } from 'lucide-react';
import { Route, Routes } from 'react-router-dom';
import { GuestRoute } from './components/auth/GuestRoute';
import { ProtectedRoute } from './components/auth/ProtectedRoute';
import { AppShell } from './components/layout/AppShell';
import { DashboardPage } from './pages/DashboardPage';
import { LoginPage } from './pages/LoginPage';
import { ModulePlaceholderPage } from './pages/ModulePlaceholderPage';
import { NotFoundPage } from './pages/NotFoundPage';
import { OnboardingPage } from './pages/OnboardingPage';
import { RegisterPage } from './pages/RegisterPage';
import { SettingsPage } from './pages/SettingsPage';

function ProtectedShellRoutes() {
  return (
    <ProtectedRoute requireBusiness>
      <AppShell>
        {(healthCtx) => (
          <Routes>
            <Route path="/" element={<DashboardPage healthCtx={healthCtx} />} />
            <Route
              path="/products"
              element={
                <ModulePlaceholderPage
                  title="Products & Inventory"
                  subtitle="Catalog management, SKU tracking, and inventory transaction ledger"
                  phaseLabel="Planned: Phase 3"
                  description="Database entities and tenant isolation are ready. Product CRUD and stock workflows arrive in Phase 3."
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
                  description="Multi-line sales cart and atomic billing will arrive in Phase 3."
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
                  description="Sequential invoice numbering and PDF generation will be added in Phase 3."
                  icon={<FileText className="h-6 w-6" />}
                />
              }
            />
            <Route
              path="/reports"
              element={
                <ModulePlaceholderPage
                  title="Reports & Analytics"
                  subtitle="Authoritative date-range revenue and expense reports"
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
                  description="FastAPI forecasting models and the AI Business Assistant will connect here in Phase 5."
                  icon={<Sparkles className="h-6 w-6" />}
                />
              }
            />
            <Route path="/settings" element={<SettingsPage />} />
            <Route path="*" element={<NotFoundPage />} />
          </Routes>
        )}
      </AppShell>
    </ProtectedRoute>
  );
}

export function App() {
  return (
    <Routes>
      <Route
        path="/login"
        element={
          <GuestRoute>
            <LoginPage />
          </GuestRoute>
        }
      />
      <Route
        path="/register"
        element={
          <GuestRoute>
            <RegisterPage />
          </GuestRoute>
        }
      />
      <Route
        path="/onboarding"
        element={
          <ProtectedRoute requireBusiness={false}>
            <OnboardingPage />
          </ProtectedRoute>
        }
      />
      <Route path="/*" element={<ProtectedShellRoutes />} />
    </Routes>
  );
}

export default App;
