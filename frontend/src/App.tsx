import React from 'react';
import { Navigate, Route, Routes } from 'react-router-dom';
import { Box, CircularProgress, Typography } from '@mui/material';
import { useAuth } from './auth/AuthContext';
import { AppShell } from './components/AppShell';
import { LoginPage } from './pages/LoginPage';
import { DashboardPage } from './pages/DashboardPage';
import { CustomersPage } from './pages/CustomersPage';
import { VehiclesPage } from './pages/VehiclesPage';
import { JobCardsPage } from './pages/JobCardsPage';
import { JobCardDetailPage } from './pages/JobCardDetailPage';
import { WaterWashPage } from './pages/WaterWashPage';
import { EstimatesPage, InvoicesPage } from './pages/BillingPages';
import { InventoryPage } from './pages/InventoryPage';
import { AppointmentsPage, ExpensesPage } from './pages/ExpensesAndAppointmentsPages';
import { ReportsPage } from './pages/ReportsPage';
import { AuditLogsPage, CatalogPage, SettingsPage } from './pages/SettingsCatalogAuditPages';
import { TutorialPage } from './pages/TutorialPage';
import { AssistantPage } from './pages/AssistantPage';

const ProtectedRoute: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const { user, loading } = useAuth();
  if (loading) {
    return (
      <Box sx={{ display: 'flex', justifyContent: 'center', alignItems: 'center', minHeight: '100vh' }}>
        <CircularProgress />
      </Box>
    );
  }
  if (!user) {
    return <Navigate to="/login" replace />;
  }
  return <>{children}</>;
};

const RequirePermission: React.FC<{ perms: string[]; children: React.ReactNode }> = ({ perms, children }) => {
  const { hasAnyPermission } = useAuth();
  if (!hasAnyPermission(...perms)) {
    return (
      <Box p={3}>
        <Typography variant="h6" color="error">Access Denied</Typography>
        <Typography variant="body2" color="text.secondary">You do not have permission to view this section.</Typography>
      </Box>
    );
  }
  return <>{children}</>;
};

export const App: React.FC = () => {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route
        path="/"
        element={
          <ProtectedRoute>
            <AppShell />
          </ProtectedRoute>
        }
      >
        <Route index element={<DashboardPage />} />
        <Route path="customers" element={<RequirePermission perms={['CUSTOMER_READ']}><CustomersPage /></RequirePermission>} />
        <Route path="vehicles" element={<RequirePermission perms={['VEHICLE_READ']}><VehiclesPage /></RequirePermission>} />
        <Route path="job-cards" element={<RequirePermission perms={['JOBCARD_READ']}><JobCardsPage /></RequirePermission>} />
        <Route path="job-cards/:id" element={<RequirePermission perms={['JOBCARD_READ']}><JobCardDetailPage /></RequirePermission>} />
        <Route path="wash" element={<RequirePermission perms={['WASH_READ']}><WaterWashPage /></RequirePermission>} />
        <Route path="estimates" element={<RequirePermission perms={['ESTIMATE_MANAGE']}><EstimatesPage /></RequirePermission>} />
        <Route path="invoices" element={<RequirePermission perms={['INVOICE_READ', 'PAYMENT_RECORD']}><InvoicesPage /></RequirePermission>} />
        <Route path="inventory" element={<RequirePermission perms={['INVENTORY_READ']}><InventoryPage /></RequirePermission>} />
        <Route path="expenses" element={<RequirePermission perms={['EXPENSE_READ']}><ExpensesPage /></RequirePermission>} />
        <Route path="appointments" element={<RequirePermission perms={['APPOINTMENT_MANAGE']}><AppointmentsPage /></RequirePermission>} />
        <Route path="reports" element={<RequirePermission perms={['REPORT_VIEW_FINANCIAL', 'REPORT_VIEW_OPS']}><ReportsPage /></RequirePermission>} />
        <Route path="catalog" element={<RequirePermission perms={['CATALOG_MANAGE']}><CatalogPage /></RequirePermission>} />
        <Route path="settings" element={<RequirePermission perms={['BRANCH_MANAGE', 'EMPLOYEE_MANAGE', 'ORG_MANAGE']}><SettingsPage /></RequirePermission>} />
        <Route path="audit" element={<RequirePermission perms={['AUDIT_VIEW']}><AuditLogsPage /></RequirePermission>} />
        <Route path="tutorial" element={<TutorialPage />} />
        <Route path="assistant" element={<AssistantPage />} />
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
};
