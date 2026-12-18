import React from 'react';
import {
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  Grid2 as Grid,
  Skeleton,
  Stack,
  Typography,
} from '@mui/material';
import {
  Build,
  CalendarMonth,
  CurrencyRupee,
  DirectionsCar,
  LocalCarWash,
  WarningAmber,
} from '@mui/icons-material';
import { useQuery } from '@tanstack/react-query';
import { useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { apiClient, unwrap } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { formatCurrency, formatDateTime } from '../utils/format';

interface DashboardData {
  todayJobCards: number;
  vehiclesReceived: number;
  inProgress: number;
  awaitingApproval: number;
  readyForDelivery: number;
  todayCompletedWashes: number;
  lowStockAlerts: number;
  upcomingAppointments: number;
  todayBilledRevenue: number | null;
  todayPaymentsCollected: number | null;
  outstandingBalances: number | null;
}

export const DashboardPage: React.FC = () => {
  const { t } = useTranslation();
  const { activeBranchId, hasPermission } = useAuth();
  const navigate = useNavigate();

  const { data: kpis, isLoading } = useQuery({
    queryKey: ['dashboard', activeBranchId],
    queryFn: async () => unwrap<DashboardData>(await apiClient.get('/reports/dashboard')),
    enabled: Boolean(activeBranchId),
  });

  const { data: activeJobs } = useQuery({
    queryKey: ['dashboard-jobs', activeBranchId],
    queryFn: async () =>
      unwrap<{ content: Array<{ id: string; jobCardNumber: string; registrationNumber: string; customerName: string; status: string; arrivalAt: string }> }>(
        await apiClient.get('/job-cards?size=6')
      ),
    enabled: Boolean(activeBranchId) && hasPermission('JOBCARD_READ'),
  });

  const { data: washQueue } = useQuery({
    queryKey: ['dashboard-wash', activeBranchId],
    queryFn: async () =>
      unwrap<Array<{ id: string; tokenNumber: string; vehicleRegistrationNumber: string; washServiceName: string; status: string }>>(
        await apiClient.get('/wash-bookings')
      ),
    enabled: Boolean(activeBranchId) && hasPermission('WASH_READ'),
  });

  const statCards = [
    { label: t('dashboard.todayJobCards'), value: kpis?.todayJobCards ?? 0, icon: <Build color="primary" />, show: hasPermission('JOBCARD_READ') },
    { label: t('dashboard.vehiclesReceived'), value: kpis?.vehiclesReceived ?? 0, icon: <DirectionsCar color="info" />, show: hasPermission('JOBCARD_READ') },
    { label: t('dashboard.inProgress'), value: kpis?.inProgress ?? 0, icon: <Build color="warning" />, show: hasPermission('JOBCARD_READ') },
    { label: t('dashboard.awaitingApproval'), value: kpis?.awaitingApproval ?? 0, icon: <WarningAmber color="secondary" />, show: hasPermission('JOBCARD_READ') },
    { label: t('dashboard.readyForDelivery'), value: kpis?.readyForDelivery ?? 0, icon: <DirectionsCar color="success" />, show: hasPermission('JOBCARD_READ') },
    { label: t('dashboard.todayWashes'), value: kpis?.todayCompletedWashes ?? 0, icon: <LocalCarWash color="info" />, show: hasPermission('WASH_READ') },
    { label: t('dashboard.lowStockAlerts'), value: kpis?.lowStockAlerts ?? 0, icon: <WarningAmber color="error" />, show: hasPermission('INVENTORY_READ') },
    { label: t('dashboard.upcomingAppointments'), value: kpis?.upcomingAppointments ?? 0, icon: <CalendarMonth color="primary" />, show: hasPermission('APPOINTMENT_MANAGE') },
  ].filter((c) => c.show);

  return (
    <Box>
      <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 2.5, flexWrap: 'wrap', gap: 1 }}>
        <Typography variant="h5">{t('dashboard.title')}</Typography>
        <Stack direction="row" spacing={1}>
          {hasPermission('JOBCARD_CREATE') && (
            <Button variant="contained" size="small" onClick={() => navigate('/job-cards')}>
              + {t('jobCard.newJobCard')}
            </Button>
          )}
          {hasPermission('WASH_MANAGE') && (
            <Button variant="outlined" size="small" onClick={() => navigate('/wash')}>
              + {t('wash.newWash')}
            </Button>
          )}
        </Stack>
      </Box>

      {isLoading ? (
        <Grid container spacing={2}>
          {[1, 2, 3, 4].map((i) => (
            <Grid key={i} size={{ xs: 6, sm: 4, md: 3 }}>
              <Skeleton variant="rounded" height={100} />
            </Grid>
          ))}
        </Grid>
      ) : (
        <Grid container spacing={2}>
          {statCards.map((c) => (
            <Grid key={c.label} size={{ xs: 6, sm: 4, md: 3 }}>
              <Card>
                <CardContent sx={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', py: 2 }}>
                  <Box>
                    <Typography variant="caption" color="text.secondary">{c.label}</Typography>
                    <Typography variant="h4" sx={{ mt: 0.5 }}>{c.value}</Typography>
                  </Box>
                  {c.icon}
                </CardContent>
              </Card>
            </Grid>
          ))}

          {kpis?.todayBilledRevenue !== null && kpis?.todayBilledRevenue !== undefined && (
            <>
              <Grid size={{ xs: 12, sm: 4 }}>
                <Card sx={{ borderLeft: '4px solid #0F2942' }}>
                  <CardContent>
                    <Box sx={{ display: 'flex', justifyContent: 'space-between' }}>
                      <Typography variant="caption" color="text.secondary">{t('dashboard.todayRevenue')}</Typography>
                      <CurrencyRupee fontSize="small" color="primary" />
                    </Box>
                    <Typography variant="h5" sx={{ mt: 0.5 }}>{formatCurrency(kpis.todayBilledRevenue)}</Typography>
                  </CardContent>
                </Card>
              </Grid>
              <Grid size={{ xs: 12, sm: 4 }}>
                <Card sx={{ borderLeft: '4px solid #15803D' }}>
                  <CardContent>
                    <Typography variant="caption" color="text.secondary">{t('dashboard.paymentsCollected')}</Typography>
                    <Typography variant="h5" color="success.main" sx={{ mt: 0.5 }}>{formatCurrency(kpis.todayPaymentsCollected)}</Typography>
                  </CardContent>
                </Card>
              </Grid>
              <Grid size={{ xs: 12, sm: 4 }}>
                <Card sx={{ borderLeft: '4px solid #DC2626' }}>
                  <CardContent>
                    <Typography variant="caption" color="text.secondary">{t('dashboard.outstandingBalance')}</Typography>
                    <Typography variant="h5" color="error.main" sx={{ mt: 0.5 }}>{formatCurrency(kpis.outstandingBalances)}</Typography>
                  </CardContent>
                </Card>
              </Grid>
            </>
          )}
        </Grid>
      )}

      <Grid container spacing={2.5} sx={{ mt: 1 }}>
        {hasPermission('JOBCARD_READ') && (
          <Grid size={{ xs: 12, lg: 7 }}>
            <Card>
              <CardContent>
                <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 1.5 }}>
                  <Typography variant="h6">{t('dashboard.recentJobs')}</Typography>
                  <Button size="small" onClick={() => navigate('/job-cards')}>{t('nav.jobCards')}</Button>
                </Box>
                {activeJobs?.content?.length ? (
                  <Stack spacing={1}>
                    {activeJobs.content.map((jc) => (
                      <Box
                        key={jc.id}
                        onClick={() => navigate(`/job-cards/${jc.id}`)}
                        sx={{
                          p: 1.5,
                          borderRadius: 2,
                          border: '1px solid #E2E8F0',
                          display: 'flex',
                          justifyContent: 'space-between',
                          alignItems: 'center',
                          cursor: 'pointer',
                          '&:hover': { bgcolor: '#F8FAFC' },
                        }}
                      >
                        <Box>
                          <Typography variant="subtitle2">{jc.jobCardNumber} — {jc.registrationNumber}</Typography>
                          <Typography variant="caption" color="text.secondary">{jc.customerName} • {formatDateTime(jc.arrivalAt)}</Typography>
                        </Box>
                        <Chip label={t(`jobCard.statuses.${jc.status}`, jc.status)} size="small" color="primary" variant="outlined" />
                      </Box>
                    ))}
                  </Stack>
                ) : (
                  <Typography variant="body2" color="text.secondary">{t('app.noData')}</Typography>
                )}
              </CardContent>
            </Card>
          </Grid>
        )}

        {hasPermission('WASH_READ') && (
          <Grid size={{ xs: 12, lg: 5 }}>
            <Card>
              <CardContent>
                <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 1.5 }}>
                  <Typography variant="h6">{t('dashboard.washQueue')}</Typography>
                  <Button size="small" onClick={() => navigate('/wash')}>{t('nav.waterWash')}</Button>
                </Box>
                {washQueue?.length ? (
                  <Stack spacing={1}>
                    {washQueue.slice(0, 6).map((w) => (
                      <Box
                        key={w.id}
                        sx={{
                          p: 1.25,
                          borderRadius: 2,
                          border: '1px solid #E2E8F0',
                          display: 'flex',
                          justifyContent: 'space-between',
                          alignItems: 'center',
                        }}
                      >
                        <Box>
                          <Typography variant="subtitle2">{w.tokenNumber} • {w.vehicleRegistrationNumber}</Typography>
                          <Typography variant="caption" color="text.secondary">{w.washServiceName}</Typography>
                        </Box>
                        <Chip label={t(`wash.statuses.${w.status}`, w.status)} size="small" color="info" />
                      </Box>
                    ))}
                  </Stack>
                ) : (
                  <Typography variant="body2" color="text.secondary">{t('app.noData')}</Typography>
                )}
              </CardContent>
            </Card>
          </Grid>
        )}
      </Grid>
    </Box>
  );
};
