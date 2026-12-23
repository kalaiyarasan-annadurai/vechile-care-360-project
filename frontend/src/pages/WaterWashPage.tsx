import React, { useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Grid2 as Grid,
  MenuItem,
  Stack,
  TextField,
  Typography,
} from '@mui/material';
import { Add, LocalCarWash, ReceiptLong } from '@mui/icons-material';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { apiClient, extractErrorMessage, unwrap } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { formatCurrency, formatDateTime, formatVehicleRegNo } from '../utils/format';

interface WashBooking {
  id: string;
  tokenNumber: string;
  bookingType: string;
  customerName: string | null;
  customerMobile: string | null;
  vehicleRegistrationNumber: string;
  vehicleType: string | null;
  washServiceName: string;
  assignedWasherId: string | null;
  assignedWasherName: string;
  status: string;
  price: number | null;
  totalAmount: number | null;
  invoiceId: string | null;
  receivedAt: string;
}

const WASH_FLOW: Record<string, string | null> = {
  RECEIVED: 'IN_PROGRESS',
  IN_PROGRESS: 'QUALITY_CHECK',
  QUALITY_CHECK: 'COMPLETED',
  COMPLETED: 'DELIVERED',
  DELIVERED: null,
  CANCELLED: null,
};

export const WaterWashPage: React.FC = () => {
  const { t } = useTranslation();
  const { activeBranchId, hasPermission } = useAuth();
  const navigate = useNavigate();
  const qc = useQueryClient();

  const [createOpen, setCreateOpen] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');
  const [washServiceId, setWashServiceId] = useState('');
  const [vehicleId, setVehicleId] = useState('');
  const [regNo, setRegNo] = useState('');
  const [customerName, setCustomerName] = useState('');
  const [customerMobile, setCustomerMobile] = useState('');
  const [bookingType, setBookingType] = useState('WALK_IN');
  const [washerId, setWasherId] = useState('');

  const { data: bookings } = useQuery({
    queryKey: ['wash-bookings', activeBranchId],
    queryFn: async () => unwrap<WashBooking[]>(await apiClient.get('/wash-bookings')),
  });

  const { data: services } = useQuery({
    queryKey: ['wash-services'],
    queryFn: async () => unwrap<Array<{ id: string; name: string; basePrice: number }>>(await apiClient.get('/wash-services')),
    enabled: createOpen,
  });

  const { data: vehicles } = useQuery({
    queryKey: ['wash-vehicles'],
    queryFn: async () => unwrap<{ content: Array<{ id: string; registrationNumber: string; customerName: string; customerMobile: string }> }>(await apiClient.get('/vehicles?size=100')),
    enabled: createOpen,
  });

  const { data: washers } = useQuery({
    queryKey: ['washers-list'],
    queryFn: async () => unwrap<Array<{ id: string; fullName: string }>>(await apiClient.get('/employees?role=WASHER')),
    enabled: createOpen || hasPermission('WASH_MANAGE'),
  });

  const createMutation = useMutation({
    mutationFn: async () =>
      unwrap<WashBooking>(
        await apiClient.post('/wash-bookings', {
          washServiceId,
          vehicleId: vehicleId || null,
          vehicleRegistrationNumber: formatVehicleRegNo(regNo),
          customerName: customerName.trim() || null,
          customerMobile: customerMobile.trim() || null,
          bookingType,
          assignedWasherId: washerId,
        })
      ),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['wash-bookings'] });
      qc.invalidateQueries({ queryKey: ['dashboard-wash'] });
      setCreateOpen(false);
      setVehicleId('');
      setRegNo('');
      setCustomerName('');
      setCustomerMobile('');
      setWasherId('');
      setErrorMsg('');
    },
    onError: (err) => setErrorMsg(extractErrorMessage(err)),
  });

  const statusMutation = useMutation({
    mutationFn: async ({ id, status }: { id: string; status: string }) =>
      apiClient.patch(`/wash-bookings/${id}/status`, { status }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['wash-bookings'] });
      qc.invalidateQueries({ queryKey: ['dashboard-wash'] });
    },
    onError: (err) => setErrorMsg(extractErrorMessage(err)),
  });

  const billMutation = useMutation({
    mutationFn: async (washBookingId: string) =>
      unwrap<{ id: string }>(await apiClient.post('/invoices', { washBookingId, invoiceType: 'NON_GST_BILL' })),
    onSuccess: (inv) => {
      qc.invalidateQueries({ queryKey: ['wash-bookings'] });
      navigate(`/invoices?highlight=${inv.id}`);
    },
    onError: (err) => setErrorMsg(extractErrorMessage(err)),
  });

  const formattedRegPreview = formatVehicleRegNo(regNo);
  const canCreate = Boolean(washServiceId && formattedRegPreview && washerId && !createMutation.isPending);

  return (
    <Box>
      <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 2, flexWrap: 'wrap', gap: 1 }}>
        <Box sx={{ display: 'flex', alignItems: 'center', gap: 1 }}>
          <LocalCarWash color="info" />
          <Typography variant="h5">{t('wash.title')}</Typography>
        </Box>
        {hasPermission('WASH_MANAGE') && (
          <Button variant="contained" startIcon={<Add />} onClick={() => setCreateOpen(true)}>
            {t('wash.newWash')}
          </Button>
        )}
      </Box>

      {errorMsg && <Alert severity="error" sx={{ mb: 2 }}>{errorMsg}</Alert>}

      <Grid container spacing={2}>
        {(bookings || []).map((wb) => {
          const next = WASH_FLOW[wb.status];
          const displayAmount = wb.price !== null && wb.price !== undefined ? wb.price : wb.totalAmount;
          return (
            <Grid key={wb.id} size={{ xs: 12, sm: 6, md: 4 }}>
              <Card>
                <CardContent>
                  <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 1 }}>
                    <Chip label={wb.tokenNumber} color="primary" size="small" sx={{ fontWeight: 700 }} />
                    <Chip label={t(`wash.statuses.${wb.status}`, wb.status)} color={wb.status === 'COMPLETED' || wb.status === 'DELIVERED' ? 'success' : 'info'} size="small" />
                  </Box>
                  <Typography variant="h6">{formatVehicleRegNo(wb.vehicleRegistrationNumber)}</Typography>
                  <Typography variant="body2" fontWeight={600}>{wb.washServiceName}</Typography>
                  <Typography variant="caption" color="text.secondary" display="block">
                    {wb.customerName || 'Walk-in'} {wb.customerMobile ? `(${wb.customerMobile})` : ''}
                  </Typography>
                  <Typography variant="caption" color="text.secondary" display="block">
                    {t('wash.assignedWasher')}: {wb.assignedWasherName || 'Unassigned'} • {formatDateTime(wb.receivedAt)}
                  </Typography>
                  {displayAmount !== null && displayAmount !== undefined && (
                    <Typography variant="subtitle2" color="primary.main" sx={{ mt: 1 }}>
                      {formatCurrency(displayAmount)}
                    </Typography>
                  )}

                  <Stack direction="row" spacing={1} sx={{ mt: 2 }}>
                    {hasPermission('WASH_MANAGE') && next && (
                      <Button
                        variant="contained"
                        size="small"
                        fullWidth
                        onClick={() => statusMutation.mutate({ id: wb.id, status: next })}
                      >
                        → {t(`wash.statuses.${next}`, next)}
                      </Button>
                    )}
                    {hasPermission('INVOICE_ISSUE') && !wb.invoiceId && wb.status !== 'CANCELLED' && (
                      <Button
                        variant="outlined"
                        size="small"
                        startIcon={<ReceiptLong />}
                        onClick={() => billMutation.mutate(wb.id)}
                      >
                        {t('wash.generateBill')}
                      </Button>
                    )}
                  </Stack>
                </CardContent>
              </Card>
            </Grid>
          );
        })}
        {(!bookings || bookings.length === 0) && (
          <Grid size={{ xs: 12 }}>
            <Typography color="text.secondary">{t('app.noData')}</Typography>
          </Grid>
        )}
      </Grid>

      <Dialog open={createOpen} onClose={() => setCreateOpen(false)} maxWidth="sm" fullWidth>
        <DialogTitle>{t('wash.newWash')}</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ mt: 1 }}>
            <TextField select label={`${t('wash.service')} *`} size="small" value={washServiceId} onChange={(e) => setWashServiceId(e.target.value)}>
              {services?.map((s) => <MenuItem key={s.id} value={s.id}>{s.name} — {formatCurrency(s.basePrice)}</MenuItem>)}
            </TextField>
            <TextField select label="Link Existing Vehicle (optional)" size="small" value={vehicleId} onChange={(e) => {
              const id = e.target.value;
              setVehicleId(id);
              const found = vehicles?.content.find((v) => v.id === id);
              if (found) {
                setRegNo(formatVehicleRegNo(found.registrationNumber));
                setCustomerName(found.customerName || '');
                setCustomerMobile(found.customerMobile || '');
              }
            }}>
              <MenuItem value="">Walk-in / Unregistered</MenuItem>
              {vehicles?.content.map((v) => (
                <MenuItem key={v.id} value={v.id}>
                  {formatVehicleRegNo(v.registrationNumber) || 'No Reg'} ({v.customerName})
                </MenuItem>
              ))}
            </TextField>
            <TextField
              label={`${t('vehicle.registrationNumber')} *`}
              size="small"
              required
              placeholder="TN 70 D 5313"
              value={regNo}
              onChange={(e) => setRegNo(e.target.value.toUpperCase())}
              onBlur={() => setRegNo(formatVehicleRegNo(regNo))}
              helperText={formattedRegPreview ? `Saved as: ${formattedRegPreview}` : 'Format: TN 70 D 5313'}
            />
            <Grid container spacing={2}>
              <Grid size={{ xs: 6 }}>
                <TextField label={t('customer.fullName')} size="small" fullWidth value={customerName} onChange={(e) => setCustomerName(e.target.value)} />
              </Grid>
              <Grid size={{ xs: 6 }}>
                <TextField label={`${t('customer.primaryMobile')} (${t('jobCard.optional')})`} size="small" fullWidth value={customerMobile} onChange={(e) => setCustomerMobile(e.target.value)} />
              </Grid>
            </Grid>
            <Grid container spacing={2}>
              <Grid size={{ xs: 6 }}>
                <TextField select label={t('wash.bookingType')} size="small" fullWidth value={bookingType} onChange={(e) => setBookingType(e.target.value)}>
                  <MenuItem value="WALK_IN">Walk-in</MenuItem>
                  <MenuItem value="BOOKED">Booked</MenuItem>
                </TextField>
              </Grid>
              <Grid size={{ xs: 6 }}>
                <TextField
                  select
                  required
                  label={`${t('wash.assignedWasher')} *`}
                  size="small"
                  fullWidth
                  value={washerId}
                  onChange={(e) => setWasherId(e.target.value)}
                  error={!washerId && createMutation.isError}
                >
                  <MenuItem value="">Select Washer *</MenuItem>
                  {washers?.map((w) => <MenuItem key={w.id} value={w.id}>{w.fullName}</MenuItem>)}
                </TextField>
              </Grid>
            </Grid>
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setCreateOpen(false)}>{t('app.cancel')}</Button>
          <Button variant="contained" disabled={!canCreate} onClick={() => createMutation.mutate()}>
            {t('app.create')}
          </Button>
        </DialogActions>
      </Dialog>
    </Box>
  );
};
