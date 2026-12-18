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
import { AssistantPage } from './pages/AssistantPage';
import { AppShell } from './components/AppShell';
import { AuthProvider, UserProfile } from './auth/AuthContext';
import { apiClient, tokenStorage } from './api/client';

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

  it('hides restricted financial navigation items for MECHANIC role', async () => {
    await i18n.changeLanguage('en');
    const mechanicProfile: UserProfile = {
      id: 'u1',
      organizationId: 'org1',
      organizationName: 'Apex Auto Care',
      primaryBranchId: 'b1',
      fullName: 'Murugan Vel',
      email: 'mechanic@vehiclecare360.local',
      mobile: '9840011004',
      preferredLanguage: 'en',
      roles: ['MECHANIC'],
      permissions: ['CUSTOMER_READ', 'VEHICLE_READ', 'JOBCARD_READ', 'JOBCARD_UPDATE', 'DIAGNOSIS_WRITE', 'REPAIR_WRITE', 'INVENTORY_READ', 'REPORT_VIEW_OPS'],
      branches: [{ id: 'b1', code: 'CHN-01', name: 'Chennai Main', stateCode: '33', state: 'Tamil Nadu', primary: true }],
    };

    vi.mocked(tokenStorage.getAccess).mockReturnValue('fake-jwt');
    vi.mocked(apiClient.get).mockResolvedValueOnce({ data: { data: mechanicProfile } });

    const qc = new QueryClient();
    render(
      <ThemeProvider theme={theme}>
        <QueryClientProvider client={qc}>
          <MemoryRouter initialEntries={['/']}>
            <AuthProvider>
              <Routes>
                <Route path="/" element={<AppShell />}>
                  <Route index element={<div>Mech Home</div>} />
                </Route>
              </Routes>
            </AuthProvider>
          </MemoryRouter>
        </QueryClientProvider>
      </ThemeProvider>
    );

    expect(await screen.findByText('Job Cards')).toBeInTheDocument();
    expect(screen.queryByText('Invoices & Billing')).not.toBeInTheDocument();
    expect(screen.queryByText('Expenses')).not.toBeInTheDocument();
    expect(screen.queryByText('Audit Logs')).not.toBeInTheDocument();
  });

  it('supports flexible job card creation without prior registration or registration number', async () => {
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
                customerMobile: '9899999999',
                customerRegistered: false,
                customerIncomplete: false,
                vehicleId: null,
                registrationNumber: 'Unregistered',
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
        return { data: { data: { content: [{ id: 'c1', fullName: 'Existing User', primaryMobile: '9800000001' }] } } };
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

    expect(await screen.findByText('Job-card-only')).toBeInTheDocument();
    fireEvent.click(await screen.findByRole('button', { name: /New Job Card/i }));

    // Switch customer & vehicle both to Add New without saving master records and without reg number
    fireEvent.click(await screen.findByRole('button', { name: /\+ Add New Customer/i }));
    fireEvent.click(screen.getByRole('button', { name: /\+ Add New Vehicle/i }));

    fireEvent.change(screen.getByLabelText(/Full Name/i), { target: { value: 'Siva Walkin' } });
    fireEvent.change(screen.getByLabelText(/Primary Mobile/i), { target: { value: '9877777777' } });

    const checkboxes = screen.getAllByRole('checkbox');
    fireEvent.click(checkboxes[0]); // switch customer to job-card-only
    fireEvent.click(checkboxes[1]); // switch vehicle to job-card-only

    fireEvent.change(screen.getByLabelText(/Model \(Optional\)/i), { target: { value: 'Activa 6G' } });

    const createBtn = screen.getByRole('button', { name: /^Create$/i });
    expect(createBtn).not.toBeDisabled();
    fireEvent.click(createBtn);

    await waitFor(() =>
      expect(vi.mocked(apiClient.post)).toHaveBeenCalledWith(
        '/job-cards',
        expect.objectContaining({
          customerMode: 'JOB_CARD_ONLY',
          vehicleMode: 'JOB_CARD_ONLY',
          customerInput: expect.objectContaining({ fullName: 'Siva Walkin', primaryMobile: '9877777777' }),
          vehicleInput: expect.objectContaining({ modelName: 'Activa 6G', registrationNumber: null }),
        }),
        expect.objectContaining({ headers: expect.objectContaining({ 'Idempotency-Key': expect.any(String) }) })
      )
    );
  });

  it('renders mobile staff tutorial page with role filters, search, and checklist progress', async () => {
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
    expect(screen.getByText(/0 of 10 lessons completed/i)).toBeInTheDocument();

    // Filter to Washer role
    fireEvent.click(screen.getByRole('tab', { name: 'Washer' }));
    expect(screen.getByText(/7. Water Wash Queue/i)).toBeInTheDocument();
    expect(screen.queryByText(/9. Dashboard KPIs/i)).not.toBeInTheDocument();

    // Mark a lesson complete
    const markBtns = screen.getAllByRole('button', { name: /Mark Completed/i });
    fireEvent.click(markBtns[0]);
    expect(await screen.findByText(/1 of 10 lessons completed/i)).toBeInTheDocument();
  });

  it('renders AI Voice Assistant page, switches Tamil/English, and displays interactive cards', async () => {
    await i18n.changeLanguage('en');
    const ownerProfile: UserProfile = {
      id: 'u-own',
      organizationId: 'org1',
      organizationName: 'Apex Auto Care',
      primaryBranchId: 'b1',
      fullName: 'Karthik Owner',
      email: 'owner@vehiclecare360.local',
      mobile: '9840011001',
      preferredLanguage: 'en',
      roles: ['OWNER'],
      permissions: ['VEHICLE_READ', 'JOBCARD_READ', 'INVENTORY_READ', 'WASH_READ', 'REPORT_VIEW_FINANCIAL'],
      branches: [{ id: 'b1', code: 'CHN-01', name: 'Chennai Main', stateCode: '33', state: 'Tamil Nadu', primary: true }],
    };

    vi.mocked(tokenStorage.getAccess).mockReturnValue('fake-jwt');
    vi.mocked(apiClient.get).mockImplementation(async (url: string) => {
      if (url.startsWith('/auth/me')) return { data: { data: ownerProfile } };
      if (url.startsWith('/assistant/capabilities')) {
        return {
          data: {
            data: {
              geminiConfigured: true,
              model: 'gemini-2.5-flash',
              canViewFinancial: true,
              canViewInventory: true,
              canViewWash: true,
              canViewVehicles: true,
              canViewJobCards: true,
            },
          },
        };
      }
      return { data: { data: null } };
    });
    vi.mocked(apiClient.post).mockResolvedValueOnce({
      data: {
        data: {
          replyText: 'Found vehicle TN09AB1234 with 2 past visits.',
          speechText: 'Found vehicle TN09AB1234 with 2 past visits.',
          transcript: 'Show history for TN09AB1234',
          language: 'en',
          mode: 'GEMINI_AI',
          cards: [
            { type: 'VEHICLE', title: 'TN09AB1234 — Yamaha MT-15', subtitle: 'Owner: Ravi • 8400 km', module: 'VEHICLE', route: '/vehicles?q=TN09AB1234' },
          ],
        },
      },
    });

    const qc = new QueryClient();
    render(
      <ThemeProvider theme={theme}>
        <QueryClientProvider client={qc}>
          <MemoryRouter initialEntries={['/assistant']}>
            <AuthProvider>
              <Routes>
                <Route path="/assistant" element={<AssistantPage />} />
              </Routes>
            </AuthProvider>
          </MemoryRouter>
        </QueryClientProvider>
      </ThemeProvider>
    );

    expect(await screen.findByText(/AI Voice & Workshop Assistant/i)).toBeInTheDocument();
    expect(await screen.findByText(/Gemini AI Active/i)).toBeInTheDocument();

    const input = screen.getByPlaceholderText(/Ask in English, Tamil, or Tanglish/i);
    fireEvent.change(input, { target: { value: 'Show history for TN09AB1234' } });
    fireEvent.click(screen.getByRole('button', { name: /^Send$/i }));

    await waitFor(() =>
      expect(vi.mocked(apiClient.post)).toHaveBeenCalledWith(
        '/assistant/chat',
        expect.objectContaining({ message: 'Show history for TN09AB1234', language: 'en' })
      )
    );
    expect(await screen.findByText(/TN09AB1234 — Yamaha MT-15/i)).toBeInTheDocument();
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
