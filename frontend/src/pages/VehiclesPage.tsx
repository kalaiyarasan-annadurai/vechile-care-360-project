import React, { useEffect, useState } from 'react';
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
  Divider,
  Drawer,
  Grid2 as Grid,
  InputAdornment,
  MenuItem,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  TextField,
  Typography,
  useMediaQuery,
  useTheme,
} from '@mui/material';
import { Add, History, Search } from '@mui/icons-material';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { apiClient, extractErrorMessage, unwrap } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { formatCurrency, formatDateTime, formatVehicleRegNo } from '../utils/format';

interface VehicleDto {
  id: string;
  customerId: string;
  customerName: string;
  customerMobile: string;
  categoryName: string;
  brandName: string;
  modelName: string;
  registrationNumber: string;
  fuelType?: string;
  colour?: string;
  vinNumber?: string;
  engineNumber?: string;
  currentOdometer: number;
  incomplete?: boolean;
}

interface VehicleHistoryDto {
  vehicle: VehicleDto;
  odometerTimeline: Array<{ date: string; odometer: number; jobCardNumber: string }>;
  jobVisits: Array<{
    id: string;
    jobCardNumber: string;
    arrivalAt: string;
    odometerReading: number;
    status: string;
    mechanicName: string;
    branchName: string;
    complaints: string[];
    diagnoses: Array<{ title: string; details: string; confidenceStatus: string; versionNumber: number; diagnosedAt: string }>;
    repairs: Array<{ description: string; qualityCheckNotes?: string; warrantyInfo?: string; completedAt?: string }>;
    partsReplaced: Array<{ partName: string; quantity: number; unitPrice: number | null; totalAmount: number | null }>;
    invoices: Array<{ id: string; invoiceNumber: string; grandTotal: number; paidAmount: number; balanceDue: number; status: string }>;
  }>;
  washVisits: Array<{ id: string; tokenNumber: string; serviceName: string; status: string; receivedAt: string; totalAmount: number | null }>;
}

export const VehiclesPage: React.FC = () => {
  const { t } = useTranslation();
  const { hasPermission } = useAuth();
  const theme = useTheme();
  const isMobile = useMediaQuery(theme.breakpoints.down('md'));
  const qc = useQueryClient();
  const [searchParams] = useSearchParams();

  const [query, setQuery] = useState(searchParams.get('q') || '');
  const [selectedVehicleId, setSelectedVehicleId] = useState<string | null>(null);
  const [createOpen, setCreateOpen] = useState(false);
  const [formError, setFormError] = useState('');

  const [customerId, setCustomerId] = useState('');
  const [categoryId, setCategoryId] = useState('');
  const [brandId, setBrandId] = useState('');
  const [modelId, setModelId] = useState('');
  const [regNo, setRegNo] = useState('');
  const [odometer, setOdometer] = useState('0');
  const [colour, setColour] = useState('');
  const [vinNumber, setVinNumber] = useState('');

  useEffect(() => {
    const q = searchParams.get('q');
    if (q !== null) setQuery(q);
  }, [searchParams]);

  const { data: searchRes } = useQuery({
    queryKey: ['vehicles-search', query],
    queryFn: async () => unwrap<{ content: VehicleDto[] }>(await apiClient.get(`/vehicles/search?query=${encodeURIComponent(query)}&size=50`)),
  });

  const { data: historyData, isLoading: historyLoading } = useQuery({
    queryKey: ['vehicle-history', selectedVehicleId],
    queryFn: async () => unwrap<VehicleHistoryDto>(await apiClient.get(`/vehicles/${selectedVehicleId}/history`)),
    enabled: Boolean(selectedVehicleId),
  });

  const { data: customers } = useQuery({
    queryKey: ['customers-dropdown'],
    queryFn: async () => unwrap<{ content: Array<{ id: string; fullName: string; primaryMobile: string }> }>(await apiClient.get('/customers?size=100')),
    enabled: createOpen,
  });

  const { data: categories } = useQuery({
    queryKey: ['vc-categories'],
    queryFn: async () => unwrap<Array<{ id: string; name: string }>>(await apiClient.get('/vehicle-catalog/categories')),
    enabled: createOpen,
  });

  const { data: brands } = useQuery({
    queryKey: ['vc-brands'],
    queryFn: async () => unwrap<Array<{ id: string; name: string }>>(await apiClient.get('/vehicle-catalog/brands')),
    enabled: createOpen,
  });

  const { data: models } = useQuery({
    queryKey: ['vc-models', brandId],
    queryFn: async () => unwrap<Array<{ id: string; name: string; categoryId: string }>>(await apiClient.get(`/vehicle-catalog/models?brandId=${brandId}`)),
    enabled: createOpen && Boolean(brandId),
  });

  const createMutation = useMutation({
    mutationFn: async () =>
      unwrap<VehicleDto>(
        await apiClient.post('/vehicles', {
          customerId: customerId || null,
          categoryId,
          brandId,
          modelId: modelId || null,
          registrationNumber: formatVehicleRegNo(regNo),
          currentOdometer: parseInt(odometer || '0', 10),
          colour,
          vinNumber: vinNumber || null,
        })
      ),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['vehicles-search'] });
      setCreateOpen(false);
      setRegNo('');
      setVinNumber('');
      setFormError('');
    },
    onError: (err) => setFormError(extractErrorMessage(err)),
  });

  const vehicles = searchRes?.content || [];

  return (
    <Box>
      <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 2, flexWrap: 'wrap', gap: 1 }}>
        <Box>
          <Typography variant="h5">{t('vehicle.title')}</Typography>
          <Typography variant="caption" color="text.secondary">{t('vehicle.searchHint')}</Typography>
        </Box>
        {hasPermission('VEHICLE_WRITE') && (
          <Button variant="contained" startIcon={<Add />} onClick={() => setCreateOpen(true)}>
            {t('vehicle.newVehicle')}
          </Button>
        )}
      </Box>

      <TextField
        fullWidth
        size="small"
        placeholder={t('vehicle.searchHint')}
        value={query}
        onChange={(e) => setQuery(e.target.value)}
        sx={{ mb: 2.5, bgcolor: 'background.paper' }}
        InputProps={{ startAdornment: <InputAdornment position="start"><Search fontSize="small" /></InputAdornment> }}
      />

      {isMobile ? (
        <Stack spacing={1.5}>
          {vehicles.map((v) => (
            <Card key={v.id}>
              <CardContent>
                <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                  <Stack direction="row" spacing={0.5} alignItems="center">
                    <Typography variant="subtitle1" fontWeight={700}>{formatVehicleRegNo(v.registrationNumber) || t('jobCard.notRegistered')}</Typography>
                    {v.incomplete && <Chip label={t('jobCard.incompleteProfile')} size="small" color="info" variant="outlined" />}
                  </Stack>
                  <Chip label={v.categoryName} size="small" />
                </Box>
                <Typography variant="body2">{v.brandName} {v.modelName} • {v.currentOdometer} km</Typography>
                <Typography variant="caption" color="text.secondary">{v.customerName} ({v.customerMobile})</Typography>
                <Box sx={{ mt: 1.5 }}>
                  <Button size="small" variant="outlined" startIcon={<History />} onClick={() => setSelectedVehicleId(v.id)}>
                    {t('vehicle.historyTitle')}
                  </Button>
                </Box>
              </CardContent>
            </Card>
          ))}
        </Stack>
      ) : (
        <Card>
          <Table>
            <TableHead>
              <TableRow>
                <TableCell>{t('vehicle.registrationNumber')}</TableCell>
                <TableCell>{t('vehicle.brand')} / {t('vehicle.model')}</TableCell>
                <TableCell>{t('vehicle.category')}</TableCell>
                <TableCell>{t('jobCard.customer')}</TableCell>
                <TableCell>{t('vehicle.odometer')}</TableCell>
                <TableCell>{t('vehicle.vinNumber')}</TableCell>
                <TableCell align="right">{t('app.actions')}</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {vehicles.length === 0 && (
                <TableRow><TableCell colSpan={7} align="center">{t('app.noData')}</TableCell></TableRow>
              )}
              {vehicles.map((v) => (
                <TableRow key={v.id} hover>
                  <TableCell sx={{ fontWeight: 700 }}>
                    {formatVehicleRegNo(v.registrationNumber) || t('jobCard.notRegistered')}{' '}
                    {v.incomplete && <Chip label={t('jobCard.incompleteProfile')} size="small" color="info" variant="outlined" sx={{ ml: 0.5 }} />}
                  </TableCell>
                  <TableCell>{v.brandName} {v.modelName}</TableCell>
                  <TableCell><Chip label={v.categoryName} size="small" /></TableCell>
                  <TableCell>{v.customerName} ({v.customerMobile})</TableCell>
                  <TableCell>{v.currentOdometer} km</TableCell>
                  <TableCell>{v.vinNumber || '—'}</TableCell>
                  <TableCell align="right">
                    <Button size="small" variant="outlined" startIcon={<History />} onClick={() => setSelectedVehicleId(v.id)}>
                      {t('vehicle.historyTitle')}
                    </Button>
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </Card>
      )}

      {/* Register Vehicle Dialog */}
      <Dialog open={createOpen} onClose={() => setCreateOpen(false)} maxWidth="sm" fullWidth>
        <DialogTitle>{t('vehicle.newVehicle')}</DialogTitle>
        <DialogContent>
          {formError && <Alert severity="error" sx={{ mb: 2 }}>{formError}</Alert>}
          <Stack spacing={2} sx={{ mt: 1 }}>
            <TextField select label={t('jobCard.customer')} size="small" value={customerId} onChange={(e) => setCustomerId(e.target.value)}>
              {customers?.content.map((c) => (
                <MenuItem key={c.id} value={c.id}>{c.fullName} ({c.primaryMobile})</MenuItem>
              ))}
            </TextField>
            <TextField select label={t('vehicle.category')} size="small" value={categoryId} onChange={(e) => setCategoryId(e.target.value)}>
              {categories?.map((c) => <MenuItem key={c.id} value={c.id}>{c.name}</MenuItem>)}
            </TextField>
            <TextField select label={t('vehicle.brand')} size="small" value={brandId} onChange={(e) => { setBrandId(e.target.value); setModelId(''); }}>
              {brands?.map((b) => <MenuItem key={b.id} value={b.id}>{b.name}</MenuItem>)}
            </TextField>
            <TextField select label={t('vehicle.model')} size="small" value={modelId} onChange={(e) => setModelId(e.target.value)} disabled={!brandId}>
              {models?.map((m) => <MenuItem key={m.id} value={m.id}>{m.name}</MenuItem>)}
            </TextField>
            <TextField
              label={`${t('vehicle.registrationNumber')} *`}
              required
              size="small"
              placeholder="TN 70 D 5313"
              value={regNo}
              onChange={(e) => setRegNo(e.target.value.toUpperCase())}
              onBlur={() => setRegNo(formatVehicleRegNo(regNo))}
              helperText={formatVehicleRegNo(regNo) ? `Saved as: ${formatVehicleRegNo(regNo)}` : 'Format: TN 70 D 5313'}
            />
            <Grid container spacing={2}>
              <Grid size={{ xs: 6 }}>
                <TextField label={t('vehicle.odometer')} type="number" size="small" fullWidth value={odometer} onChange={(e) => setOdometer(e.target.value)} />
              </Grid>
              <Grid size={{ xs: 6 }}>
                <TextField label={t('vehicle.colour')} size="small" fullWidth value={colour} onChange={(e) => setColour(e.target.value)} />
              </Grid>
            </Grid>
            <TextField label={t('vehicle.vinNumber')} size="small" value={vinNumber} onChange={(e) => setVinNumber(e.target.value)} />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setCreateOpen(false)}>{t('app.cancel')}</Button>
          <Button variant="contained" disabled={!categoryId || !brandId || !formatVehicleRegNo(regNo) || createMutation.isPending} onClick={() => createMutation.mutate()}>
            {t('app.save')}
          </Button>
        </DialogActions>
      </Dialog>

      {/* Complete Service History Drawer */}
      <Drawer anchor="right" open={Boolean(selectedVehicleId)} onClose={() => setSelectedVehicleId(null)} sx={{ '& .MuiDrawer-paper': { width: { xs: '100%', md: 640 }, p: 3 } }}>
        {historyLoading && <Typography>{t('app.loading')}</Typography>}
        {historyData && (
          <Box>
            <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 1 }}>
              <Box>
                <Typography variant="h6">{formatVehicleRegNo(historyData.vehicle.registrationNumber)} — {historyData.vehicle.brandName} {historyData.vehicle.modelName}</Typography>
                <Typography variant="body2" color="text.secondary">
                  {historyData.vehicle.customerName} ({historyData.vehicle.customerMobile}) • {historyData.vehicle.currentOdometer} km
                </Typography>
              </Box>
              <Button size="small" onClick={() => setSelectedVehicleId(null)}>{t('app.close')}</Button>
            </Box>
            <Divider sx={{ my: 2 }} />

            <Typography variant="subtitle1" gutterBottom>{t('nav.jobCards')} ({historyData.jobVisits.length})</Typography>
            <Stack spacing={2} sx={{ mb: 3 }}>
              {historyData.jobVisits.map((visit) => (
                <Card key={visit.id} variant="outlined">
                  <CardContent>
                    <Box sx={{ display: 'flex', justifyContent: 'space-between', mb: 1 }}>
                      <Typography variant="subtitle2">{visit.jobCardNumber} • {visit.odometerReading} km</Typography>
                      <Chip label={t(`jobCard.statuses.${visit.status}`, visit.status)} size="small" color="primary" />
                    </Box>
                    <Typography variant="caption" color="text.secondary" display="block" gutterBottom>
                      {formatDateTime(visit.arrivalAt)} • {visit.branchName} • {visit.mechanicName || 'Unassigned'}
                    </Typography>

                    {visit.complaints.length > 0 && (
                      <Box sx={{ mt: 1 }}>
                        <Typography variant="caption" fontWeight={700}>{t('vehicle.complaints')}:</Typography>
                        {visit.complaints.map((c, idx) => <Typography key={idx} variant="body2">• {c}</Typography>)}
                      </Box>
                    )}
                    {visit.diagnoses.length > 0 && (
                      <Box sx={{ mt: 1 }}>
                        <Typography variant="caption" fontWeight={700}>{t('vehicle.diagnoses')}:</Typography>
                        {visit.diagnoses.map((d, idx) => (
                          <Typography key={idx} variant="body2">• v{d.versionNumber} [{d.confidenceStatus}] {d.title} — {d.details}</Typography>
                        ))}
                      </Box>
                    )}
                    {visit.repairs.length > 0 && (
                      <Box sx={{ mt: 1 }}>
                        <Typography variant="caption" fontWeight={700}>{t('vehicle.repairs')}:</Typography>
                        {visit.repairs.map((r, idx) => (
                          <Typography key={idx} variant="body2">• {r.description} {r.qualityCheckNotes ? `(QC: ${r.qualityCheckNotes})` : ''}</Typography>
                        ))}
                      </Box>
                    )}
                    {visit.partsReplaced.length > 0 && (
                      <Box sx={{ mt: 1 }}>
                        <Typography variant="caption" fontWeight={700}>{t('vehicle.partsReplaced')}:</Typography>
                        {visit.partsReplaced.map((p, idx) => (
                          <Typography key={idx} variant="body2">
                            • {p.partName} × {p.quantity} {p.totalAmount !== null ? `(${formatCurrency(p.totalAmount)})` : ''}
                          </Typography>
                        ))}
                      </Box>
                    )}
                    {visit.invoices.length > 0 && (
                      <Box sx={{ mt: 1 }}>
                        <Typography variant="caption" fontWeight={700}>{t('vehicle.invoices')}:</Typography>
                        {visit.invoices.map((inv) => (
                          <Typography key={inv.id} variant="body2">
                            • {inv.invoiceNumber}: {formatCurrency(inv.grandTotal)} ({inv.status})
                          </Typography>
                        ))}
                      </Box>
                    )}
                  </CardContent>
                </Card>
              ))}
              {historyData.jobVisits.length === 0 && <Typography variant="body2" color="text.secondary">{t('app.noData')}</Typography>}
            </Stack>

            <Typography variant="subtitle1" gutterBottom>{t('vehicle.washVisits')} ({historyData.washVisits.length})</Typography>
            <Stack spacing={1}>
              {historyData.washVisits.map((w) => (
                <Box key={w.id} sx={{ p: 1.25, border: '1px solid #E2E8F0', borderRadius: 1.5, display: 'flex', justifyContent: 'space-between' }}>
                  <Box>
                    <Typography variant="body2" fontWeight={600}>{w.tokenNumber} — {w.serviceName}</Typography>
                    <Typography variant="caption" color="text.secondary">{formatDateTime(w.receivedAt)}</Typography>
                  </Box>
                  <Chip label={w.status} size="small" />
                </Box>
              ))}
              {historyData.washVisits.length === 0 && <Typography variant="body2" color="text.secondary">{t('app.noData')}</Typography>}
            </Stack>
          </Box>
        )}
      </Drawer>
    </Box>
  );
};
