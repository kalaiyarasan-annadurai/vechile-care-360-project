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
  ChevronRight,
  CurrencyRupee,
  DirectionsCar,
  LocalCarWash,
  Mic,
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
  const { user, activeBranchId, hasPermission } = useAuth();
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
    { label: t('dashboard.todayJobCards'), value: kpis?.todayJobCards ?? 0, icon: <Build sx={{ color: '#0284C7' }} />, bg: '#E0F2FE', show: hasPermission('JOBCARD_READ') },
    { label: t('dashboard.vehiclesReceived'), value: kpis?.vehiclesReceived ?? 0, icon: <DirectionsCar sx={{ color: '#2563EB' }} />, bg: '#DBEAFE', show: hasPermission('JOBCARD_READ') },
    { label: t('dashboard.inProgress'), value: kpis?.inProgress ?? 0, icon: <Build sx={{ color: '#D97706' }} />, bg: '#FEF3C7', show: hasPermission('JOBCARD_READ') },
    { label: t('dashboard.awaitingApproval'), value: kpis?.awaitingApproval ?? 0, icon: <WarningAmber sx={{ color: '#EA580C' }} />, bg: '#FFEDD5', show: hasPermission('JOBCARD_READ') },
    { label: t('dashboard.readyForDelivery'), value: kpis?.readyForDelivery ?? 0, icon: <DirectionsCar sx={{ color: '#16A34A' }} />, bg: '#DCFCE7', show: hasPermission('JOBCARD_READ') },
    { label: t('dashboard.todayWashes'), value: kpis?.todayCompletedWashes ?? 0, icon: <LocalCarWash sx={{ color: '#0891B2' }} />, bg: '#CFFAFE', show: hasPermission('WASH_READ') },
    { label: t('dashboard.lowStockAlerts'), value: kpis?.lowStockAlerts ?? 0, icon: <WarningAmber sx={{ color: '#DC2626' }} />, bg: '#FEE2E2', show: hasPermission('INVENTORY_READ') },
    { label: t('dashboard.upcomingAppointments'), value: kpis?.upcomingAppointments ?? 0, icon: <CalendarMonth sx={{ color: '#4F46E5' }} />, bg: '#E0E7FF', show: hasPermission('APPOINTMENT_MANAGE') },
  ].filter((c) => c.show);

  const activeBranch = user?.branches.find((b) => b.id === activeBranchId);

  return (
    <Box>
      {/* Modern Hero Strip */}
      <Card
        sx={{
          mb: 2.5,
          background: 'radial-gradient(circle at 90% 20%, rgba(56, 189, 248, 0.25) 0%, transparent 45%), linear-gradient(135deg, #071222 0%, #0B1F3A 55%, #174578 100%)',
          color: '#FFFFFF',
          border: 'none',
          boxShadow: '0 12px 32px rgba(11, 31, 58, 0.18)',
        }}
      >
        <CardContent sx={{ p: { xs: 2, sm: 2.75 } }}>
          <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', flexWrap: 'wrap', gap: 1.5 }}>
            <Box>
              <Typography variant="caption" sx={{ color: '#7DD3FC', fontWeight: 600 }}>
                {activeBranch?.name || user?.organizationName}
              </Typography>
              <Typography variant="h5" sx={{ color: '#FFFFFF', mt: 0.25 }}>
                {t('dashboard.title')}
              </Typography>
            </Box>
            <Stack direction="row" spacing={1} flexWrap="wrap" gap={1}>
              {hasPermission('JOBCARD_CREATE') && (
                <Button
                  variant="contained"
                  size="small"
                  onClick={() => navigate('/job-cards')}
                  sx={{ bgcolor: '#38BDF8', color: '#071222', '&:hover': { bgcolor: '#7DD3FC' } }}
                >
                  + {t('jobCard.newJobCard')}
                </Button>
              )}
              {hasPermission('WASH_MANAGE') && (
                <Button
                  variant="outlined"
                  size="small"
                  onClick={() => navigate('/wash')}
                  sx={{ color: '#FFFFFF', borderColor: 'rgba(255,255,255,0.35)' }}
                >
                  + {t('wash.newWash')}
                </Button>
              )}
              <Button
                variant="outlined"
                size="small"
                startIcon={<Mic />}
                onClick={() => navigate('/assistant')}
                sx={{ color: '#FDE68A', borderColor: 'rgba(253,230,138,0.45)' }}
              >
                {t('nav.assistant')}
              </Button>
            </Stack>
          </Box>
        </CardContent>
      </Card>

      {isLoading ? (
        <Grid container spacing={1.5}>
          {[1, 2, 3, 4].map((i) => (
            <Grid key={i} size={{ xs: 6, sm: 4, md: 3 }}>
              <Skeleton variant="rounded" height={96} sx={{ borderRadius: 4 }} />
            </Grid>
          ))}
        </Grid>
      ) : (
        <Grid container spacing={1.5}>
          {statCards.map((c) => (
            <Grid key={c.label} size={{ xs: 6, sm: 4, md: 3 }}>
              <Card>
                <CardContent sx={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', py: 2, px: 2 }}>
                  <Box sx={{ minWidth: 0 }}>
                    <Typography variant="caption" color="text.secondary" noWrap display="block">
                      {c.label}
                    </Typography>
                    <Typography variant="h4" sx={{ mt: 0.25, fontSize: { xs: '1.6rem', sm: '2rem' } }}>
                      {c.value}
                    </Typography>
                  </Box>
                  <Box
                    sx={{
                      width: 42,
                      height: 42,
                      borderRadius: 3,
                      bgcolor: c.bg,
                      display: 'flex',
                      alignItems: 'center',
                      justifyContent: 'center',
                      flexShrink: 0,
                    }}
                  >
                    {c.icon}
                  </Box>
                </CardContent>
              </Card>
            </Grid>
          ))}

          {kpis?.todayBilledRevenue !== null && kpis?.todayBilledRevenue !== undefined && (
            <>
              <Grid size={{ xs: 12, sm: 4 }}>
                <Card sx={{ borderTop: '3px solid #0B1F3A' }}>
                  <CardContent>
                    <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                      <Typography variant="caption" color="text.secondary">{t('dashboard.todayRevenue')}</Typography>
                      <CurrencyRupee fontSize="small" color="primary" />
                    </Box>
                    <Typography variant="h5" sx={{ mt: 0.5 }}>{formatCurrency(kpis.todayBilledRevenue)}</Typography>
                  </CardContent>
                </Card>
              </Grid>
              <Grid size={{ xs: 12, sm: 4 }}>
                <Card sx={{ borderTop: '3px solid #16A34A' }}>
                  <CardContent>
                    <Typography variant="caption" color="text.secondary">{t('dashboard.paymentsCollected')}</Typography>
                    <Typography variant="h5" color="success.main" sx={{ mt: 0.5 }}>{formatCurrency(kpis.todayPaymentsCollected)}</Typography>
                  </CardContent>
                </Card>
              </Grid>
              <Grid size={{ xs: 12, sm: 4 }}>
                <Card sx={{ borderTop: '3px solid #DC2626' }}>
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

      <Grid container spacing={2} sx={{ mt: 1 }}>
        {hasPermission('JOBCARD_READ') && (
          <Grid size={{ xs: 12, lg: 7 }}>
            <Card>
              <CardContent>
                <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 1.5 }}>
                  <Typography variant="h6">{t('dashboard.recentJobs')}</Typography>
                  <Button size="small" endIcon={<ChevronRight />} onClick={() => navigate('/job-cards')}>{t('nav.jobCards')}</Button>
                </Box>
                {activeJobs?.content?.length ? (
                  <Stack spacing={1}>
                    {activeJobs.content.map((jc) => (
                      <Box
                        key={jc.id}
                        onClick={() => navigate(`/job-cards/${jc.id}`)}
                        sx={{
                          p: 1.5,
                          borderRadius: 3,
                          bgcolor: '#F8FAFC',
                          border: '1px solid rgba(15, 23, 42, 0.06)',
                          display: 'flex',
                          justifyContent: 'space-between',
                          alignItems: 'center',
                          gap: 1,
                          cursor: 'pointer',
                          '&:hover': { bgcolor: '#EFF6FF' },
                        }}
                      >
                        <Box sx={{ minWidth: 0 }}>
                          <Typography variant="subtitle2" noWrap>{jc.jobCardNumber} — {jc.registrationNumber}</Typography>
                          <Typography variant="caption" color="text.secondary" noWrap display="block">
                            {jc.customerName} • {formatDateTime(jc.arrivalAt)}
                          </Typography>
                        </Box>
                        <Chip label={t(`jobCard.statuses.${jc.status}`, jc.status)} size="small" color="secondary" variant="outlined" />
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
                  <Button size="small" endIcon={<ChevronRight />} onClick={() => navigate('/wash')}>{t('nav.waterWash')}</Button>
                </Box>
                {washQueue?.length ? (
                  <Stack spacing={1}>
                    {washQueue.slice(0, 6).map((w) => (
                      <Box
                        key={w.id}
                        onClick={() => navigate('/wash')}
                        sx={{
                          p: 1.25,
                          borderRadius: 3,
                          bgcolor: '#F8FAFC',
                          border: '1px solid rgba(15, 23, 42, 0.06)',
                          display: 'flex',
                          justifyContent: 'space-between',
                          alignItems: 'center',
                          cursor: 'pointer',
                        }}
                      >
                        <Box sx={{ minWidth: 0 }}>
                          <Typography variant="subtitle2" noWrap>{w.tokenNumber} • {w.vehicleRegistrationNumber}</Typography>
                          <Typography variant="caption" color="text.secondary" noWrap display="block">{w.washServiceName}</Typography>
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
