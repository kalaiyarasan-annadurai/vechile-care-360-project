import React from 'react';
import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { ThemeProvider } from '@mui/material';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { theme } from './theme';
import i18n from './i18n';
import { LoginPage } from './pages/LoginPage';
import { JobCardsPage } from './pages/JobCardsPage';
import { TutorialPage } from './pages/TutorialPage';
import { AppShell } from './components/AppShell';
import { AuthProvider, UserProfile } from './auth/AuthContext';
import { apiClient, tokenStorage } from './api/client';
import { formatVehicleRegNo, lookupStateFromPostalCode } from './utils/format';

vi.mock('./api/client', () => ({
  apiClient: {
    get: vi.fn().mockResolvedValue({ data: { data: null } }),
    post: vi.fn(),
    patch: vi.fn().mockResolvedValue({ data: { data: null } }),
  },
  tokenStorage: {
    getAccess: vi.fn(() => null),
    getRefresh: vi.fn(() => null),
    getBranchId: vi.fn(() => null),
    setTokens: vi.fn(),
    setBranchId: vi.fn(),
    clear: vi.fn(),
  },
  unwrap: (r: { data: { data: unknown } }) => r.data.data,
  extractErrorMessage: () => 'Invalid credentials',
}));

describe('VehicleCare 360 Frontend', () => {
  it('formats vehicle registration numbers and resolves Indian PIN states', () => {
    expect(formatVehicleRegNo('Tn11bs4050')).toBe('TN 11 BS 4050');
    expect(formatVehicleRegNo('TN70D5313')).toBe('TN 70 D 5313');
    expect(formatVehicleRegNo('tn 70-d-5313')).toBe('TN 70 D 5313');
    expect(formatVehicleRegNo('22bh1234aa')).toBe('22 BH 1234 AA');

    expect(lookupStateFromPostalCode('635303')).toBe('Tamil Nadu');
    expect(lookupStateFromPostalCode('560001')).toBe('Karnataka');
    expect(lookupStateFromPostalCode('605001')).toBe('Puducherry');
    expect(lookupStateFromPostalCode('123')).toBeNull();
  });

  it('renders login page and switches between English and Tamil', async () => {
    await i18n.changeLanguage('en');
    const qc = new QueryClient();
    render(
      <ThemeProvider theme={theme}>
        <QueryClientProvider client={qc}>
          <MemoryRouter>
            <AuthProvider>
              <LoginPage />
            </AuthProvider>
          </MemoryRouter>
        </QueryClientProvider>
      </ThemeProvider>
    );

    expect(screen.getByText(/Sign in to VehicleCare 360/i)).toBeInTheDocument();

    const langSelect = screen.getByRole('combobox');
    fireEvent.mouseDown(langSelect);
    const tamilOption = await screen.findByText('தமிழ்');
    fireEvent.click(tamilOption);

    expect(await screen.findByText(/வெஹிகிள்கேர் 360 உள்நுழைவு/i)).toBeInTheDocument();
  });

  it('removes AI and crossed-out sidebar screens while keeping Water Wash and core menu items', async () => {
    await i18n.changeLanguage('en');
    const ownerProfile: UserProfile = {
      id: 'u1',
      organizationId: 'org1',
      organizationName: 'Apex Auto Care',
      primaryBranchId: 'b1',
      fullName: 'Karthik Owner',
      email: 'owner@vehiclecare360.local',
      mobile: '9840011001',
      preferredLanguage: 'en',
      roles: ['OWNER'],
      permissions: [
        'CUSTOMER_READ', 'VEHICLE_READ', 'JOBCARD_READ', 'WASH_READ',
        'ESTIMATE_MANAGE', 'INVOICE_READ', 'INVENTORY_READ', 'EXPENSE_READ',
        'APPOINTMENT_MANAGE', 'REPORT_VIEW_OPS', 'CATALOG_MANAGE', 'AUDIT_VIEW',
      ],
      branches: [{ id: 'b1', code: 'CHN-01', name: 'Chennai Main', stateCode: '33', state: 'Tamil Nadu', primary: true }],
    };

    vi.mocked(tokenStorage.getAccess).mockReturnValue('fake-jwt');
    vi.mocked(apiClient.get).mockResolvedValueOnce({ data: { data: ownerProfile } });

    const qc = new QueryClient();
    render(
      <ThemeProvider theme={theme}>
        <QueryClientProvider client={qc}>
          <MemoryRouter initialEntries={['/']}>
            <AuthProvider>
              <Routes>
                <Route path="/" element={<AppShell />}>
                  <Route index element={<div>Home</div>} />
                </Route>
              </Routes>
            </AuthProvider>
          </MemoryRouter>
        </QueryClientProvider>
      </ThemeProvider>
    );

    expect(await screen.findByText('Job Cards')).toBeInTheDocument();
    expect(screen.getByText('Water Wash')).toBeInTheDocument();
    expect(screen.getByText('Invoices & Billing')).toBeInTheDocument();
    expect(screen.queryByText('AI Voice Assistant')).not.toBeInTheDocument();
    expect(screen.queryByText('Estimates')).not.toBeInTheDocument();
    expect(screen.queryByText('Inventory & Parts')).not.toBeInTheDocument();
    expect(screen.queryByText('Expenses')).not.toBeInTheDocument();
    expect(screen.queryByText('Appointments')).not.toBeInTheDocument();
    expect(screen.queryByText('Catalog & Taxes')).not.toBeInTheDocument();
    expect(screen.queryByText('Audit Logs')).not.toBeInTheDocument();
  });

  it('requires vehicle number, allows optional mobile, and formats vehicle registration number on job card creation', async () => {
    await i18n.changeLanguage('en');
    const recepProfile: UserProfile = {
      id: 'u2',
      organizationId: 'org1',
      organizationName: 'Apex Auto Care',
      primaryBranchId: 'b1',
      fullName: 'Receptionist',
      email: 'recep@vehiclecare360.local',
      mobile: '9840011003',
      preferredLanguage: 'en',
      roles: ['RECEPTIONIST'],
      permissions: ['CUSTOMER_READ', 'CUSTOMER_WRITE', 'VEHICLE_READ', 'VEHICLE_WRITE', 'JOBCARD_READ', 'JOBCARD_CREATE'],
      branches: [{ id: 'b1', code: 'CHN-01', name: 'Chennai Main', stateCode: '33', state: 'Tamil Nadu', primary: true }],
    };

    vi.mocked(tokenStorage.getAccess).mockReturnValue('fake-jwt');
    vi.mocked(apiClient.get).mockImplementation(async (url: string) => {
      if (url.startsWith('/auth/me')) return { data: { data: recepProfile } };
      if (url.startsWith('/job-cards')) {
        return {
          data: {
            data: {
              content: [{
                id: 'jc-1',
                jobCardNumber: 'JC-001',
                customerId: null,
                customerName: 'Walkin Raja',
                customerMobile: '',
                customerRegistered: false,
                customerIncomplete: false,
                vehicleId: null,
                registrationNumber: 'TN70D5313',
                vehicleName: 'Bajaj Pulsar',
                vehicleRegistered: false,
                vehicleIncomplete: false,
                odometerReading: 1200,
                assignedMechanicName: '',
                estimateAmount: null,
                approvalStatus: 'PENDING',
                status: 'VEHICLE_RECEIVED',
                arrivalAt: '2026-12-18T00:00:00Z',
              }],
            },
          },
        };
      }
      if (url.startsWith('/customers')) {
        return { data: { data: { content: [] } } };
      }
      if (url.startsWith('/vehicles/search')) {
        return { data: { data: { content: [] } } };
      }
      if (url.startsWith('/vehicle-catalog/categories')) {
        return { data: { data: [{ id: 'cat1', name: 'Two-Wheeler' }] } };
      }
      if (url.startsWith('/vehicle-catalog/brands')) {
        return { data: { data: [{ id: 'br1', name: 'Honda' }] } };
      }
      return { data: { data: [] } };
    });
    vi.mocked(apiClient.post).mockResolvedValueOnce({ data: { data: { summary: { id: 'jc-new-1' } } } });

    const qc = new QueryClient();
    render(
      <ThemeProvider theme={theme}>
        <QueryClientProvider client={qc}>
          <MemoryRouter initialEntries={['/job-cards']}>
            <AuthProvider>
              <Routes>
                <Route path="/job-cards" element={<JobCardsPage />} />
                <Route path="/job-cards/:id" element={<div>Job Card Detail View</div>} />
              </Routes>
            </AuthProvider>
          </MemoryRouter>
        </QueryClientProvider>
      </ThemeProvider>
    );

    expect(await screen.findByText('TN 70 D 5313')).toBeInTheDocument();
    fireEvent.click(await screen.findByRole('button', { name: /New Job Card/i }));

    fireEvent.click(await screen.findByRole('button', { name: /\+ Add New Customer/i }));
    fireEvent.click(screen.getByRole('button', { name: /\+ Add New Vehicle/i }));

    fireEvent.change(screen.getByLabelText(/Full Name/i), { target: { value: 'Siva Walkin' } });
    // Leave mobile empty (optional!)

    const checkboxes = screen.getAllByRole('checkbox');
    fireEvent.click(checkboxes[0]); // job-card-only customer
    fireEvent.click(checkboxes[1]); // job-card-only vehicle

    const createBtn = screen.getByRole('button', { name: /^Create$/i });
    expect(createBtn).toBeDisabled(); // Vehicle number is mandatory!

    fireEvent.change(screen.getByLabelText(/Registration Number/i), { target: { value: 'tn11bs4050' } });
    expect(createBtn).not.toBeDisabled();
    fireEvent.click(createBtn);

    await waitFor(() =>
      expect(vi.mocked(apiClient.post)).toHaveBeenCalledWith(
        '/job-cards',
        expect.objectContaining({
          customerMode: 'JOB_CARD_ONLY',
          vehicleMode: 'JOB_CARD_ONLY',
          customerInput: expect.objectContaining({ fullName: 'Siva Walkin', primaryMobile: null }),
          vehicleInput: expect.objectContaining({ registrationNumber: 'TN 11 BS 4050' }),
        }),
        expect.objectContaining({ headers: expect.objectContaining({ 'Idempotency-Key': expect.any(String) }) })
      )
    );
  });

  it('renders mobile staff tutorial page without AI lesson', async () => {
    await i18n.changeLanguage('en');
    localStorage.clear();
    const washerProfile: UserProfile = {
      id: 'u-wash',
      organizationId: 'org1',
      organizationName: 'Apex Auto Care',
      primaryBranchId: 'b1',
      fullName: 'Arun Kumar',
      email: 'washer@vehiclecare360.local',
      mobile: '9840011006',
      preferredLanguage: 'en',
      roles: ['WASHER'],
      permissions: ['WASH_READ', 'WASH_WRITE'],
      branches: [{ id: 'b1', code: 'CHN-01', name: 'Chennai Main', stateCode: '33', state: 'Tamil Nadu', primary: true }],
    };

    vi.mocked(tokenStorage.getAccess).mockReturnValue('fake-jwt');
    vi.mocked(apiClient.get).mockResolvedValueOnce({ data: { data: washerProfile } });

    const qc = new QueryClient();
    render(
      <ThemeProvider theme={theme}>
        <QueryClientProvider client={qc}>
          <MemoryRouter initialEntries={['/tutorial']}>
            <AuthProvider>
              <Routes>
                <Route path="/tutorial" element={<TutorialPage />} />
              </Routes>
            </AuthProvider>
          </MemoryRouter>
        </QueryClientProvider>
      </ThemeProvider>
    );

    expect(await screen.findByText(/Mobile Staff Training & Quick Guide/i)).toBeInTheDocument();
    expect(screen.queryByText(/AI Voice & Text Assistant/i)).not.toBeInTheDocument();
  });

  it('shows 1-tap Install App prompt when beforeinstallprompt event fires', async () => {
    await i18n.changeLanguage('en');
    sessionStorage.clear();
    const qc = new QueryClient();
    render(
      <ThemeProvider theme={theme}>
        <QueryClientProvider client={qc}>
          <MemoryRouter>
            <AuthProvider>
              <LoginPage />
            </AuthProvider>
          </MemoryRouter>
        </QueryClientProvider>
      </ThemeProvider>
    );

    const promptMock = vi.fn().mockResolvedValue(undefined);
    const installEvt = new Event('beforeinstallprompt') as Event & {
      prompt: () => Promise<void>;
      userChoice: Promise<{ outcome: 'accepted' | 'dismissed' }>;
    };
    installEvt.prompt = promptMock;
    installEvt.userChoice = Promise.resolve({ outcome: 'accepted' });
    window.dispatchEvent(installEvt);

    const installBtn = await screen.findByRole('button', { name: /Install App/i });
    fireEvent.click(installBtn);
    await waitFor(() => expect(promptMock).toHaveBeenCalledTimes(1));

    const apkLink = screen.getByRole('link', { name: /Download Android APK/i });
    expect(apkLink).toHaveAttribute('href', '/downloads/VehicleCare360.apk');
  });
});
