import React, { useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Checkbox,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Drawer,
  FormControlLabel,
  Grid2 as Grid,
  IconButton,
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
import { Add, Edit, Search, Visibility } from '@mui/icons-material';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useForm } from 'react-hook-form';
import { z } from 'zod';
import { zodResolver } from '@hookform/resolvers/zod';
import { useTranslation } from 'react-i18next';
import { apiClient, extractErrorMessage, unwrap } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { formatCurrency, formatDateTime, formatVehicleRegNo, lookupStateFromPostalCode } from '../utils/format';

interface CustomerDto {
  id: string;
  fullName: string;
  primaryMobile: string;
  altMobile?: string;
  email?: string;
  address?: string;
  city?: string;
  state?: string;
  stateCode?: string;
  postalCode?: string;
  notes?: string;
  preferredLanguage: string;
  status: string;
  incomplete?: boolean;
  vehicleCount: number;
  outstandingBalance: number;
  createdAt: string;
}

interface CustomerProfile {
  customer: CustomerDto;
  consents: Record<string, boolean>;
  vehicles: Array<{ id: string; registrationNumber: string; brand: string; model: string; category: string; currentOdometer: number }>;
  invoices: Array<{ id: string; invoiceNumber: string; invoiceDate: string; grandTotal: number; paidAmount: number; balanceDue: number; status: string }>;
  visitHistory: Array<{ id: string; jobCardNumber: string; registrationNumber: string; status: string; arrivalAt: string; odometerReading: number }>;
}

export const CustomersPage: React.FC = () => {
  const { t } = useTranslation();
  const { hasPermission } = useAuth();
  const theme = useTheme();
  const isMobile = useMediaQuery(theme.breakpoints.down('md'));
  const qc = useQueryClient();

  const [query, setQuery] = useState('');
  const [dialogOpen, setDialogOpen] = useState(false);
  const [editing, setEditing] = useState<CustomerDto | null>(null);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [duplicateAlert, setDuplicateAlert] = useState<string | null>(null);
  const [formError, setFormError] = useState('');

  const schema = z.object({
    fullName: z.string().min(2, t('validation.required')),
    primaryMobile: z.string().regex(/^$|^[0-9+\-\s]{8,18}$/, t('validation.invalidMobile')).optional(),
    altMobile: z.string().optional(),
    email: z.string().email(t('validation.invalidEmail')).or(z.literal('')).optional(),
    address: z.string().optional(),
    city: z.string().optional(),
    state: z.string().optional(),
    postalCode: z.string().optional(),
    notes: z.string().optional(),
    preferredLanguage: z.enum(['en', 'ta']).default('en'),
    serviceConsent: z.boolean().default(true),
    promoConsent: z.boolean().default(false),
    whatsappConsent: z.boolean().default(false),
  });

  type FormValues = z.infer<typeof schema>;

  const { register, handleSubmit, reset, watch, setValue, formState: { errors } } = useForm<FormValues>({
    resolver: zodResolver(schema),
    defaultValues: { preferredLanguage: 'en', serviceConsent: true, promoConsent: false, whatsappConsent: false, state: 'Tamil Nadu' },
  });

  const { data: listData, isLoading } = useQuery({
    queryKey: ['customers', query],
    queryFn: async () => unwrap<{ content: CustomerDto[] }>(await apiClient.get(`/customers?query=${encodeURIComponent(query)}&size=50`)),
  });

  const { data: profileData } = useQuery({
    queryKey: ['customer-profile', selectedId],
    queryFn: async () => unwrap<CustomerProfile>(await apiClient.get(`/customers/${selectedId}`)),
    enabled: Boolean(selectedId),
  });

  const saveMutation = useMutation({
    mutationFn: async (vals: FormValues) => {
      if (editing) {
        return unwrap<CustomerDto>(await apiClient.put(`/customers/${editing.id}`, vals));
      }
      return unwrap<CustomerDto>(await apiClient.post('/customers', vals));
    },
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['customers'] });
      setDialogOpen(false);
      setEditing(null);
      setFormError('');
    },
    onError: (err) => setFormError(extractErrorMessage(err)),
  });

  const openCreate = () => {
    setEditing(null);
    setDuplicateAlert(null);
    setFormError('');
    reset({ fullName: '', primaryMobile: '', altMobile: '', email: '', address: '', city: '', state: 'Tamil Nadu', postalCode: '', notes: '', preferredLanguage: 'en', serviceConsent: true, promoConsent: false, whatsappConsent: false });
    setDialogOpen(true);
  };

  const openEdit = (c: CustomerDto) => {
    setEditing(c);
    setDuplicateAlert(null);
    setFormError('');
    reset({
      fullName: c.fullName,
      primaryMobile: c.primaryMobile,
      altMobile: c.altMobile || '',
      email: c.email || '',
      address: c.address || '',
      city: c.city || '',
      state: c.state || 'Tamil Nadu',
      postalCode: c.postalCode || '',
      notes: c.notes || '',
      preferredLanguage: c.preferredLanguage === 'ta' ? 'ta' : 'en',
      serviceConsent: true,
      promoConsent: false,
      whatsappConsent: false,
    });
    setDialogOpen(true);
  };

  const checkMobileDuplicate = async (mobile: string) => {
    if (editing || mobile.replace(/[^0-9]/g, '').length < 10) {
      setDuplicateAlert(null);
      return;
    }
    try {
      const res = unwrap<{ exists: boolean; customer?: CustomerDto }>(
        await apiClient.get(`/customers/check-duplicate?mobile=${encodeURIComponent(mobile)}`)
      );
      if (res.exists && res.customer) {
        setDuplicateAlert(`Existing customer found: ${res.customer.fullName} (${res.customer.primaryMobile})`);
      } else {
        setDuplicateAlert(null);
      }
    } catch {
      setDuplicateAlert(null);
    }
  };

  const customers = listData?.content || [];

  return (
    <Box>
      <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 2, flexWrap: 'wrap', gap: 1 }}>
        <Typography variant="h5">{t('customer.title')}</Typography>
        {hasPermission('CUSTOMER_WRITE') && (
          <Button variant="contained" startIcon={<Add />} onClick={openCreate}>
            {t('customer.newCustomer')}
          </Button>
        )}
      </Box>

      <TextField
        fullWidth
        size="small"
        placeholder={t('app.searchPlaceholder')}
        value={query}
        onChange={(e) => setQuery(e.target.value)}
        sx={{ mb: 2, bgcolor: 'background.paper' }}
        InputProps={{ startAdornment: <InputAdornment position="start"><Search fontSize="small" /></InputAdornment> }}
      />

      {isMobile ? (
        <Stack spacing={1.5}>
          {customers.map((c) => (
            <Card key={c.id}>
              <CardContent>
                <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start' }}>
                  <Box>
                    <Typography variant="subtitle1">
                      {c.fullName}{' '}
                      {c.incomplete && <Chip label={t('jobCard.incompleteProfile')} size="small" color="info" variant="outlined" />}
                    </Typography>
                    <Typography variant="body2" color="text.secondary">{c.primaryMobile} • {c.city || '—'}</Typography>
                  </Box>
                  <Chip label={`${c.vehicleCount} ${t('customer.vehiclesCount')}`} size="small" />
                </Box>
                <Box sx={{ mt: 1.5, display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                  <Typography variant="body2" color={c.outstandingBalance > 0 ? 'error.main' : 'text.secondary'}>
                    {t('customer.outstanding')}: {formatCurrency(c.outstandingBalance)}
                  </Typography>
                  <Stack direction="row" spacing={1}>
                    <Button size="small" onClick={() => setSelectedId(c.id)}>{t('customer.profile')}</Button>
                    {hasPermission('CUSTOMER_WRITE') && (
                      <IconButton size="small" onClick={() => openEdit(c)}><Edit fontSize="small" /></IconButton>
                    )}
                  </Stack>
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
                <TableCell>{t('customer.fullName')}</TableCell>
                <TableCell>{t('customer.primaryMobile')}</TableCell>
                <TableCell>{t('customer.city')}</TableCell>
                <TableCell>{t('customer.vehiclesCount')}</TableCell>
                <TableCell>{t('customer.outstanding')}</TableCell>
                <TableCell align="right">{t('app.actions')}</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {!isLoading && customers.length === 0 && (
                <TableRow><TableCell colSpan={6} align="center">{t('app.noData')}</TableCell></TableRow>
              )}
              {customers.map((c) => (
                <TableRow key={c.id} hover>
                  <TableCell>
                    {c.fullName}{' '}
                    {c.incomplete && <Chip label={t('jobCard.incompleteProfile')} size="small" color="info" variant="outlined" sx={{ ml: 0.5 }} />}
                  </TableCell>
                  <TableCell>{c.primaryMobile}</TableCell>
                  <TableCell>{c.city || '—'}</TableCell>
                  <TableCell><Chip label={c.vehicleCount} size="small" /></TableCell>
                  <TableCell sx={{ color: c.outstandingBalance > 0 ? 'error.main' : 'inherit' }}>
                    {formatCurrency(c.outstandingBalance)}
                  </TableCell>
                  <TableCell align="right">
                    <IconButton size="small" onClick={() => setSelectedId(c.id)} title={t('customer.profile')}>
                      <Visibility fontSize="small" />
                    </IconButton>
                    {hasPermission('CUSTOMER_WRITE') && (
                      <IconButton size="small" onClick={() => openEdit(c)} title={t('app.edit')}>
                        <Edit fontSize="small" />
                      </IconButton>
                    )}
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </Card>
      )}

      {/* Create / Edit Dialog */}
      <Dialog open={dialogOpen} onClose={() => setDialogOpen(false)} maxWidth="sm" fullWidth>
        <DialogTitle>{editing ? t('app.edit') : t('customer.newCustomer')}</DialogTitle>
        <Box component="form" onSubmit={handleSubmit((v) => saveMutation.mutate(v))}>
          <DialogContent>
            {formError && <Alert severity="error" sx={{ mb: 2 }}>{formError}</Alert>}
            {duplicateAlert && <Alert severity="warning" sx={{ mb: 2 }}>{duplicateAlert}</Alert>}
            <Grid container spacing={2}>
              <Grid size={{ xs: 12, sm: 6 }}>
                <TextField label={t('customer.fullName')} fullWidth size="small" {...register('fullName')} error={Boolean(errors.fullName)} helperText={errors.fullName?.message} />
              </Grid>
              <Grid size={{ xs: 12, sm: 6 }}>
                <TextField
                  label={`${t('customer.primaryMobile')} (${t('jobCard.optional')})`}
                  fullWidth
                  size="small"
                  {...register('primaryMobile')}
                  onBlur={(e) => checkMobileDuplicate(e.target.value)}
                  error={Boolean(errors.primaryMobile)}
                  helperText={errors.primaryMobile?.message}
                />
              </Grid>
              <Grid size={{ xs: 12, sm: 6 }}>
                <TextField label={t('customer.altMobile')} fullWidth size="small" {...register('altMobile')} />
              </Grid>
              <Grid size={{ xs: 12, sm: 6 }}>
                <TextField label={t('customer.email')} fullWidth size="small" {...register('email')} error={Boolean(errors.email)} helperText={errors.email?.message} />
              </Grid>
              <Grid size={{ xs: 12 }}>
                <TextField label={t('customer.address')} fullWidth size="small" {...register('address')} />
              </Grid>
              <Grid size={{ xs: 6, sm: 4 }}>
                <TextField label={t('customer.city')} fullWidth size="small" {...register('city')} />
              </Grid>
              <Grid size={{ xs: 6, sm: 4 }}>
                <TextField label={t('customer.state')} fullWidth size="small" {...register('state')} InputLabelProps={{ shrink: Boolean(watch('state')) || undefined }} />
              </Grid>
              <Grid size={{ xs: 6, sm: 4 }}>
                <TextField
                  label={t('customer.postalCode')}
                  fullWidth
                  size="small"
                  {...register('postalCode')}
                  onChange={(e) => {
                    const val = e.target.value;
                    setValue('postalCode', val);
                    const detected = lookupStateFromPostalCode(val);
                    if (detected) {
                      setValue('state', detected);
                    }
                  }}
                />
              </Grid>
              <Grid size={{ xs: 6, sm: 6 }}>
                <TextField select label={t('customer.preferredLanguage')} fullWidth size="small" value={watch('preferredLanguage')} onChange={(e) => setValue('preferredLanguage', e.target.value as 'en' | 'ta')}>
                  <MenuItem value="en">English</MenuItem>
                  <MenuItem value="ta">தமிழ்</MenuItem>
                </TextField>
              </Grid>
              <Grid size={{ xs: 12 }}>
                <TextField label={t('app.notes')} fullWidth size="small" multiline rows={2} {...register('notes')} />
              </Grid>
              <Grid size={{ xs: 12 }}>
                <FormControlLabel control={<Checkbox checked={watch('serviceConsent')} onChange={(e) => setValue('serviceConsent', e.target.checked)} />} label={t('customer.serviceConsent')} />
                <FormControlLabel control={<Checkbox checked={watch('whatsappConsent')} onChange={(e) => setValue('whatsappConsent', e.target.checked)} />} label={t('customer.whatsappConsent')} />
                <FormControlLabel control={<Checkbox checked={watch('promoConsent')} onChange={(e) => setValue('promoConsent', e.target.checked)} />} label={t('customer.promoConsent')} />
              </Grid>
            </Grid>
          </DialogContent>
          <DialogActions>
            <Button onClick={() => setDialogOpen(false)}>{t('app.cancel')}</Button>
            <Button type="submit" variant="contained" disabled={saveMutation.isPending}>{t('app.save')}</Button>
          </DialogActions>
        </Box>
      </Dialog>

      {/* Profile Drawer */}
      <Drawer anchor="right" open={Boolean(selectedId)} onClose={() => setSelectedId(null)} sx={{ '& .MuiDrawer-paper': { width: { xs: '100%', sm: 480 }, p: 2.5 } }}>
        {profileData && (
          <Box>
            <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 2 }}>
              <Typography variant="h6">{profileData.customer.fullName}</Typography>
              <Button size="small" onClick={() => setSelectedId(null)}>{t('app.close')}</Button>
            </Box>
            <Typography variant="body2" color="text.secondary" gutterBottom>
              {profileData.customer.primaryMobile} • {profileData.customer.email || 'No email'} • {profileData.customer.city || ''}
            </Typography>
            <Typography variant="subtitle2" sx={{ mt: 2, mb: 1 }}>{t('customer.vehiclesCount')}</Typography>
            <Stack spacing={1}>
              {profileData.vehicles.map((v) => (
                <Card key={v.id} variant="outlined">
                  <CardContent sx={{ py: 1, '&:last-child': { pb: 1 } }}>
                    <Typography variant="subtitle2">{formatVehicleRegNo(v.registrationNumber) || v.registrationNumber}</Typography>
                    <Typography variant="caption" color="text.secondary">{v.brand} {v.model} ({v.category}) • {v.currentOdometer} km</Typography>
                  </CardContent>
                </Card>
              ))}
            </Stack>
            <Typography variant="subtitle2" sx={{ mt: 2.5, mb: 1 }}>{t('customer.visitHistory')}</Typography>
            <Stack spacing={1}>
              {profileData.visitHistory.map((vh) => (
                <Box key={vh.id} sx={{ p: 1, border: '1px solid #E2E8F0', borderRadius: 1.5 }}>
                  <Typography variant="body2" fontWeight={600}>{vh.jobCardNumber} — {formatVehicleRegNo(vh.registrationNumber) || vh.registrationNumber}</Typography>
                  <Typography variant="caption" color="text.secondary">{vh.status} • {formatDateTime(vh.arrivalAt)} • {vh.odometerReading} km</Typography>
                </Box>
              ))}
              {profileData.visitHistory.length === 0 && <Typography variant="body2" color="text.secondary">{t('app.noData')}</Typography>}
            </Stack>
          </Box>
        )}
      </Drawer>
    </Box>
  );
};
