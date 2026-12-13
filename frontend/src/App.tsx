import { BarChart3, Sparkles } from 'lucide-react';
import { Route, Routes } from 'react-router-dom';
import { GuestRoute } from './components/auth/GuestRoute';
import { ProtectedRoute } from './components/auth/ProtectedRoute';
import { AppShell } from './components/layout/AppShell';
import { CategoriesPage } from './pages/CategoriesPage';
import { CustomersPage } from './pages/CustomersPage';
import { DashboardPage } from './pages/DashboardPage';
import { InventoryPage } from './pages/InventoryPage';
import { InvoicesPage } from './pages/InvoicesPage';
import { LoginPage } from './pages/LoginPage';
import { ModulePlaceholderPage } from './pages/ModulePlaceholderPage';
import { NotFoundPage } from './pages/NotFoundPage';
import { OnboardingPage } from './pages/OnboardingPage';
import { PaymentsPage } from './pages/PaymentsPage';
import { PosPage } from './pages/PosPage';
import { ProductsPage } from './pages/ProductsPage';
import { RegisterPage } from './pages/RegisterPage';
import { SettingsPage } from './pages/SettingsPage';

function ProtectedShellRoutes() {
  return (
    <ProtectedRoute requireBusiness>
      <AppShell>
        {(healthCtx) => (
          <Routes>
            <Route path="/" element={<DashboardPage healthCtx={healthCtx} />} />
            <Route path="/categories" element={<CategoriesPage />} />
            <Route path="/products" element={<ProductsPage />} />
            <Route path="/inventory" element={<InventoryPage />} />
            <Route path="/customers" element={<CustomersPage />} />
            <Route path="/sales" element={<PosPage />} />
            <Route path="/invoices" element={<InvoicesPage />} />
            <Route path="/payments" element={<PaymentsPage />} />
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
