import React, { useMemo, useState } from 'react';
import {
  Alert,
  Autocomplete,
  Box,
  Button,
  Card,
  CardContent,
  Checkbox,
  Chip,
  Collapse,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Divider,
  FormControlLabel,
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
  ToggleButton,
  ToggleButtonGroup,
  Typography,
  useMediaQuery,
  useTheme,
} from '@mui/material';
import { Add, ExpandLess, ExpandMore, PersonAdd, Search, TwoWheeler } from '@mui/icons-material';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { apiClient, extractErrorMessage, unwrap } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { formatCurrency, formatDateTime, formatVehicleRegNo, lookupStateFromPostalCode } from '../utils/format';

interface JobCardSummary {
  id: string;
  jobCardNumber: string;
  customerId: string | null;
  customerName: string;
  customerMobile: string;
  customerRegistered: boolean;
  customerIncomplete: boolean;
  vehicleId: string | null;
  registrationNumber: string;
  vehicleName: string;
  vehicleRegistered: boolean;
  vehicleIncomplete: boolean;
  odometerReading: number;
  assignedMechanicName: string;
  estimateAmount: number | null;
  approvalStatus: string;
  status: string;
  arrivalAt: string;
}

interface CustomerOption {
  id: string;
  fullName: string;
  primaryMobile: string;
  city?: string;
  incomplete?: boolean;
}

interface VehicleOption {
  id: string;
  customerId: string | null;
  customerName: string | null;
  customerMobile: string | null;
  categoryId: string;
  categoryName: string;
  brandId: string;
  brandName: string;
  modelId: string | null;
  modelName: string;
  registrationNumber: string;
  currentOdometer: number;
  incomplete?: boolean;
}

type IntakeMode = 'EXISTING' | 'NEW';

const JOB_STATUSES = [
  'VEHICLE_RECEIVED',
  'REPAIR_IN_PROGRESS',
  'READY_FOR_DELIVERY',
  'DELIVERED',
  'CANCELLED',
];

const NEXT_SIMPLE_STATUS: Record<string, string | null> = {
  DRAFT: 'REPAIR_IN_PROGRESS',
  VEHICLE_RECEIVED: 'REPAIR_IN_PROGRESS',
  INSPECTION_PENDING: 'REPAIR_IN_PROGRESS',
  DIAGNOSIS_IN_PROGRESS: 'READY_FOR_DELIVERY',
  ESTIMATE_PENDING: 'READY_FOR_DELIVERY',
  WAITING_FOR_CUSTOMER_APPROVAL: 'READY_FOR_DELIVERY',
  APPROVED: 'REPAIR_IN_PROGRESS',
  REPAIR_IN_PROGRESS: 'READY_FOR_DELIVERY',
  WAITING_FOR_PARTS: 'REPAIR_IN_PROGRESS',
  QUALITY_CHECK: 'READY_FOR_DELIVERY',
  READY_FOR_DELIVERY: 'DELIVERED',
  DELIVERED: null,
  CANCELLED: null,
};

const newIdempotencyKey = () =>
  typeof crypto !== 'undefined' && crypto.randomUUID
    ? crypto.randomUUID()
    : `jc-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;

export const JobCardsPage: React.FC = () => {
  const { t } = useTranslation();
  const { hasPermission, activeBranchId } = useAuth();
  const theme = useTheme();
  const isMobile = useMediaQuery(theme.breakpoints.down('md'));
  const navigate = useNavigate();
  const qc = useQueryClient();

  const [query, setQuery] = useState('');
  const [stateGroup, setStateGroup] = useState<'ACTIVE' | 'COMPLETED' | ''>('ACTIVE');
  const [statusFilter, setStatusFilter] = useState('');
  const [createOpen, setCreateOpen] = useState(false);
  const [formError, setFormError] = useState('');
  const [idemKey, setIdemKey] = useState<string>(newIdempotencyKey);

  // Customer section state
  const [custInputMode, setCustInputMode] = useState<IntakeMode>('EXISTING');
  const [selectedCustomer, setSelectedCustomer] = useState<CustomerOption | null>(null);
  const [saveCustomerMaster, setSaveCustomerMaster] = useState(true);
  const [custMoreOpen, setCustMoreOpen] = useState(false);
  const [custName, setCustName] = useState('');
  const [custMobile, setCustMobile] = useState('');
  const [custAltMobile, setCustAltMobile] = useState('');
  const [custEmail, setCustEmail] = useState('');
  const [custAddress, setCustAddress] = useState('');
  const [custCity, setCustCity] = useState('');
  const [custState, setCustState] = useState('');
  const [custPostalCode, setCustPostalCode] = useState('');
  const [custNotes, setCustNotes] = useState('');
  const [useExistingOnDup, setUseExistingOnDup] = useState(false);

  // Vehicle section state
  const [vehInputMode, setVehInputMode] = useState<IntakeMode>('EXISTING');
  const [selectedVehicle, setSelectedVehicle] = useState<VehicleOption | null>(null);
  const [saveVehicleMaster, setSaveVehicleMaster] = useState(true);
  const [vehMoreOpen, setVehMoreOpen] = useState(false);
  const [vehCategoryId, setVehCategoryId] = useState('');
  const [vehBrandId, setVehBrandId] = useState('');
  const [vehModelId, setVehModelId] = useState('');
  const [vehModelText, setVehModelText] = useState('');
  const [vehRegNo, setVehRegNo] = useState('');
  const [vehVariant, setVehVariant] = useState('');
  const [vehYear, setVehYear] = useState('');
  const [vehFuelType, setVehFuelType] = useState('');
  const [vehColour, setVehColour] = useState('');
  const [vehVin, setVehVin] = useState('');
  const [vehEngineNo, setVehEngineNo] = useState('');
  const [vehNotes, setVehNotes] = useState('');
  const [ownershipOverride, setOwnershipOverride] = useState(false);
  const [ownershipReason, setOwnershipReason] = useState('');

  // Job card visit fields
  const [serviceTypeId, setServiceTypeId] = useState('');
  const [odometer, setOdometer] = useState('0');
  const [fuelLevel, setFuelLevel] = useState('HALF');
  const [condition, setCondition] = useState('');
  const [existingDamage, setExistingDamage] = useState('');
  const [expectedDelivery, setExpectedDelivery] = useState('');
  const [complaint, setComplaint] = useState('');
  const [mechanicId, setMechanicId] = useState('');

  const { data: listData } = useQuery({
    queryKey: ['job-cards', activeBranchId, query, stateGroup, statusFilter],
    queryFn: async () =>
      unwrap<{ content: JobCardSummary[] }>(
        await apiClient.get(
          `/job-cards?query=${encodeURIComponent(query)}&stateGroup=${encodeURIComponent(stateGroup)}&status=${encodeURIComponent(statusFilter)}&size=50`
        )
      ),
  });

  const quickStatusMutation = useMutation({
    mutationFn: async ({ id, status }: { id: string; status: string }) =>
      apiClient.patch(`/job-cards/${id}/status`, { status }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['job-cards'] });
      qc.invalidateQueries({ queryKey: ['dashboard'] });
      qc.invalidateQueries({ queryKey: ['dashboard-jobs'] });
    },
  });

  const { data: customers } = useQuery({
    queryKey: ['jc-customers'],
    queryFn: async () => unwrap<{ content: CustomerOption[] }>(await apiClient.get('/customers?size=100')),
    enabled: createOpen,
  });

  const { data: vehicles } = useQuery({
    queryKey: ['jc-vehicles'],
    queryFn: async () => unwrap<{ content: VehicleOption[] }>(await apiClient.get('/vehicles/search?query=&size=100')),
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
    queryKey: ['vc-models', vehBrandId],
    queryFn: async () => unwrap<Array<{ id: string; name: string; categoryId: string }>>(await apiClient.get(`/vehicle-catalog/models?brandId=${vehBrandId}`)),
    enabled: createOpen && Boolean(vehBrandId),
  });

  const { data: services } = useQuery({
    queryKey: ['jc-services'],
    queryFn: async () => unwrap<Array<{ id: string; name: string; effectiveLabourPrice: number }>>(await apiClient.get('/services')),
    enabled: createOpen,
  });

  const { data: mechanics } = useQuery({
    queryKey: ['jc-mechanics'],
    queryFn: async () => unwrap<Array<{ id: string; fullName: string }>>(await apiClient.get('/employees?role=MECHANIC')),
    enabled: createOpen,
  });

  const duplicateCustomerMatch = useMemo(() => {
    if (custInputMode !== 'NEW') return null;
    const digits = custMobile.replace(/[^0-9]/g, '');
    if (digits.length < 8) return null;
    return (customers?.content || []).find((c) => c.primaryMobile.replace(/[^0-9]/g, '') === digits) || null;
  }, [custInputMode, custMobile, customers]);

  const vehicleOwnershipMismatch = useMemo(() => {
    if (vehInputMode !== 'EXISTING' || !selectedVehicle) return false;
    if (custInputMode === 'EXISTING' && selectedCustomer && selectedVehicle.customerId) {
      return selectedVehicle.customerId !== selectedCustomer.id;
    }
    if (custInputMode === 'NEW' && selectedVehicle.customerId) {
      return true;
    }
    return false;
  }, [vehInputMode, selectedVehicle, custInputMode, selectedCustomer]);

  const resetForm = () => {
    setFormError('');
    setIdemKey(newIdempotencyKey());
    setCustInputMode('EXISTING');
    setSelectedCustomer(null);
    setSaveCustomerMaster(true);
    setCustMoreOpen(false);
    setCustName('');
    setCustMobile('');
    setCustAltMobile('');
    setCustEmail('');
    setCustAddress('');
    setCustCity('');
    setCustState('');
    setCustPostalCode('');
    setCustNotes('');
    setUseExistingOnDup(false);

    setVehInputMode('EXISTING');
    setSelectedVehicle(null);
    setSaveVehicleMaster(true);
    setVehMoreOpen(false);
    setVehCategoryId('');
    setVehBrandId('');
    setVehModelId('');
    setVehModelText('');
    setVehRegNo('');
    setVehVariant('');
    setVehYear('');
    setVehFuelType('');
    setVehColour('');
    setVehVin('');
    setVehEngineNo('');
    setVehNotes('');
    setOwnershipOverride(false);
    setOwnershipReason('');

    setServiceTypeId('');
    setOdometer('0');
    setFuelLevel('HALF');
    setCondition('');
    setExistingDamage('');
    setExpectedDelivery('');
    setComplaint('');
    setMechanicId('');
  };

  const openCreateDialog = () => {
    resetForm();
    setCreateOpen(true);
  };

  const createMutation = useMutation({
    mutationFn: async () => {
      const resolvedCustomerMode =
        custInputMode === 'EXISTING' ? 'EXISTING' : saveCustomerMaster ? 'QUICK_REGISTER' : 'JOB_CARD_ONLY';
      const resolvedVehicleMode =
        vehInputMode === 'EXISTING' ? 'EXISTING' : saveVehicleMaster ? 'QUICK_REGISTER' : 'JOB_CARD_ONLY';

      const selectedCatName = categories?.find((c) => c.id === vehCategoryId)?.name || null;
      const selectedBrandName = brands?.find((b) => b.id === vehBrandId)?.name || null;
      const selectedModelName = models?.find((m) => m.id === vehModelId)?.name || vehModelText.trim() || null;

      const payload = {
        customerMode: resolvedCustomerMode,
        customerId: custInputMode === 'EXISTING' ? selectedCustomer?.id || null : null,
        customerInput:
          custInputMode === 'NEW'
            ? {
                fullName: custName.trim(),
                primaryMobile: custMobile.trim() || null,
                altMobile: custAltMobile.trim() || null,
                email: custEmail.trim() || null,
                address: custAddress.trim() || null,
                city: custCity.trim() || null,
                state: custState.trim() || null,
                postalCode: custPostalCode.trim() || null,
                notes: custNotes.trim() || null,
                useExistingIfDuplicate: useExistingOnDup,
              }
            : null,
        vehicleMode: resolvedVehicleMode,
        vehicleId: vehInputMode === 'EXISTING' ? selectedVehicle?.id || null : null,
        vehicleInput:
          vehInputMode === 'NEW'
            ? {
                categoryId: vehCategoryId || null,
                categoryName: selectedCatName,
                brandId: vehBrandId || null,
                brandName: selectedBrandName,
                modelId: vehModelId || null,
                modelName: selectedModelName,
                registrationNumber: formatVehicleRegNo(vehRegNo) || null,
                variant: vehVariant.trim() || null,
                manufacturingYear: vehYear ? parseInt(vehYear, 10) : null,
                fuelType: vehFuelType.trim() || null,
                colour: vehColour.trim() || null,
                vinNumber: vehVin.trim() || null,
                engineNumber: vehEngineNo.trim() || null,
                currentOdometer: parseInt(odometer || '0', 10),
                notes: vehNotes.trim() || null,
              }
            : null,
        ownershipMismatchOverride: vehicleOwnershipMismatch ? ownershipOverride : false,
        ownershipMismatchReason: vehicleOwnershipMismatch ? ownershipReason.trim() || null : null,
        serviceTypeId: serviceTypeId || null,
        odometerReading: parseInt(odometer || '0', 10),
        fuelLevel,
        vehicleCondition: condition || null,
        existingDamage: existingDamage || null,
        assignedMechanicId: mechanicId || null,
        estimatedDeliveryAt: expectedDelivery ? new Date(expectedDelivery).toISOString() : null,
        idempotencyKey: idemKey,
        complaints: complaint.trim() ? [{ complaintText: complaint.trim(), severity: 'MEDIUM' }] : [],
      };

      return unwrap<{ summary: { id: string } }>(
        await apiClient.post('/job-cards', payload, { headers: { 'Idempotency-Key': idemKey } })
      );
    },
    onSuccess: (res) => {
      qc.invalidateQueries({ queryKey: ['job-cards'] });
      qc.invalidateQueries({ queryKey: ['customers'] });
      qc.invalidateQueries({ queryKey: ['vehicles-search'] });
      setCreateOpen(false);
      navigate(`/job-cards/${res.summary.id}`);
    },
    onError: (err) => setFormError(extractErrorMessage(err)),
  });

  const canSubmit = useMemo(() => {
    const custValid =
      custInputMode === 'EXISTING'
        ? Boolean(selectedCustomer)
        : custName.trim().length >= 2 && (custMobile.trim() === '' || custMobile.replace(/[^0-9]/g, '').length >= 8);
    const formattedReg = formatVehicleRegNo(vehRegNo);
    const vehValid =
      vehInputMode === 'EXISTING'
        ? Boolean(selectedVehicle)
        : saveVehicleMaster
        ? Boolean(vehCategoryId && vehBrandId && formattedReg)
        : Boolean(formattedReg);
    const mismatchOk = !vehicleOwnershipMismatch || ownershipOverride;
    return custValid && vehValid && mismatchOk && !createMutation.isPending;
  }, [
    custInputMode, selectedCustomer, custName, custMobile,
    vehInputMode, selectedVehicle, saveVehicleMaster, vehCategoryId, vehBrandId, vehRegNo,
    vehicleOwnershipMismatch, ownershipOverride, createMutation.isPending,
  ]);

  const jobs = listData?.content || [];
  const allVehicles = vehicles?.content || [];
  const orderedVehicles = useMemo(() => {
    if (custInputMode === 'EXISTING' && selectedCustomer) {
      const own = allVehicles.filter((v) => v.customerId === selectedCustomer.id);
      const others = allVehicles.filter((v) => v.customerId !== selectedCustomer.id);
      return [...own, ...others];
    }
    return allVehicles;
  }, [allVehicles, custInputMode, selectedCustomer]);

  return (
    <Box>
      <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 2, flexWrap: 'wrap', gap: 1 }}>
        <Typography variant="h5">{t('jobCard.title')}</Typography>
        {hasPermission('JOBCARD_CREATE') && (
          <Button variant="contained" startIcon={<Add />} onClick={openCreateDialog}>
            {t('jobCard.newJobCard')}
          </Button>
        )}
      </Box>

      <Stack direction="row" spacing={1} sx={{ mb: 2, flexWrap: 'wrap', gap: 1 }} alignItems="center">
        <ToggleButtonGroup
          size="small"
          exclusive
          value={stateGroup}
          onChange={(_, val) => {
            if (val !== null) {
              setStateGroup(val);
              setStatusFilter('');
            }
          }}
        >
          <ToggleButton value="ACTIVE">Active</ToggleButton>
          <ToggleButton value="COMPLETED">Delivered / History</ToggleButton>
          <ToggleButton value="">All</ToggleButton>
        </ToggleButtonGroup>
      </Stack>

      <Grid container spacing={1.5} sx={{ mb: 2 }}>
        <Grid size={{ xs: 12, sm: 8 }}>
          <TextField
            fullWidth
            size="small"
            placeholder={t('app.searchPlaceholder')}
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            sx={{ bgcolor: 'background.paper' }}
            InputProps={{ startAdornment: <InputAdornment position="start"><Search fontSize="small" /></InputAdornment> }}
          />
        </Grid>
        <Grid size={{ xs: 12, sm: 4 }}>
          <TextField
            select
            fullWidth
            size="small"
            label={t('app.status')}
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value)}
            sx={{ bgcolor: 'background.paper' }}
          >
            <MenuItem value="">All</MenuItem>
            {JOB_STATUSES.map((s) => (
              <MenuItem key={s} value={s}>{t(`jobCard.statuses.${s}`, s)}</MenuItem>
            ))}
          </TextField>
        </Grid>
      </Grid>

      {isMobile ? (
        <Stack spacing={1.5}>
          {jobs.length === 0 && (
            <Typography color="text.secondary" sx={{ textAlign: 'center', py: 4 }}>{t('app.noData')}</Typography>
          )}
          {jobs.map((jc) => {
            const nextSt = NEXT_SIMPLE_STATUS[jc.status];
            return (
              <Card key={jc.id} onClick={() => navigate(`/job-cards/${jc.id}`)} sx={{ cursor: 'pointer' }}>
                <CardContent>
                  <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 1, mb: 0.75 }}>
                    <Chip label={jc.jobCardNumber} size="small" color="primary" sx={{ fontWeight: 700 }} />
                    <Chip
                      label={t(`jobCard.statuses.${jc.status}`, jc.status)}
                      size="small"
                      color={jc.status === 'DELIVERED' || jc.status === 'READY_FOR_DELIVERY' ? 'success' : 'info'}
                    />
                  </Box>
                  <Typography variant="h6" sx={{ fontWeight: 700 }}>
                    {formatVehicleRegNo(jc.registrationNumber) || jc.registrationNumber}
                  </Typography>
                  {jc.vehicleName && (
                    <Typography variant="body2" fontWeight={600}>{jc.vehicleName}</Typography>
                  )}
                  <Typography variant="caption" color="text.secondary" display="block">
                    {jc.customerName}{jc.customerMobile ? ` (${jc.customerMobile})` : ''}
                  </Typography>
                  <Typography variant="caption" color="text.secondary" display="block">
                    {formatDateTime(jc.arrivalAt)}
                  </Typography>
                  {jc.estimateAmount !== null && jc.estimateAmount > 0 && (
                    <Typography variant="subtitle2" color="primary.main" sx={{ mt: 0.75 }}>
                      {formatCurrency(jc.estimateAmount)}
                    </Typography>
                  )}
                  {hasPermission('JOBCARD_UPDATE') && nextSt && (
                    <Button
                      variant="contained"
                      size="small"
                      fullWidth
                      sx={{ mt: 1.5 }}
                      onClick={(e) => {
                        e.stopPropagation();
                        quickStatusMutation.mutate({ id: jc.id, status: nextSt });
                      }}
                    >
                      → {t(`jobCard.statuses.${nextSt}`, nextSt)}
                    </Button>
                  )}
                </CardContent>
              </Card>
            );
          })}
        </Stack>
      ) : (
        <Card>
          <Table>
            <TableHead>
              <TableRow>
                <TableCell>{t('jobCard.number')}</TableCell>
                <TableCell>{t('jobCard.vehicle')}</TableCell>
                <TableCell>{t('jobCard.customer')}</TableCell>
                <TableCell>{t('jobCard.assignedMechanic')}</TableCell>
                <TableCell>{t('app.status')}</TableCell>
                <TableCell>{t('app.total')}</TableCell>
                <TableCell>{t('app.date')}</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {jobs.length === 0 && (
                <TableRow><TableCell colSpan={7} align="center">{t('app.noData')}</TableCell></TableRow>
              )}
              {jobs.map((jc) => (
                <TableRow key={jc.id} hover onClick={() => navigate(`/job-cards/${jc.id}`)} sx={{ cursor: 'pointer' }}>
                  <TableCell sx={{ fontWeight: 700 }}>{jc.jobCardNumber}</TableCell>
                  <TableCell>
                    <Typography variant="body2" fontWeight={700}>
                      {formatVehicleRegNo(jc.registrationNumber) || jc.registrationNumber}
                    </Typography>
                    <Typography variant="caption" color="text.secondary">{jc.vehicleName}</Typography>
                  </TableCell>
                  <TableCell>
                    <Typography variant="body2">{jc.customerName}</Typography>
                    {jc.customerMobile && (
                      <Typography variant="caption" color="text.secondary">{jc.customerMobile}</Typography>
                    )}
                  </TableCell>
                  <TableCell>{jc.assignedMechanicName || '—'}</TableCell>
                  <TableCell>
                    <Chip
                      label={t(`jobCard.statuses.${jc.status}`, jc.status)}
                      size="small"
                      color={jc.status === 'DELIVERED' || jc.status === 'READY_FOR_DELIVERY' ? 'success' : 'primary'}
                      variant="outlined"
                    />
                  </TableCell>
                  <TableCell>{jc.estimateAmount !== null ? formatCurrency(jc.estimateAmount) : '—'}</TableCell>
                  <TableCell>{formatDateTime(jc.arrivalAt)}</TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </Card>
      )}

      <Dialog open={createOpen} onClose={() => setCreateOpen(false)} maxWidth="md" fullWidth fullScreen={isMobile}>
        <DialogTitle>{t('jobCard.newJobCard')}</DialogTitle>
        <DialogContent dividers>
          {formError && <Alert severity="error" sx={{ mb: 2 }}>{formError}</Alert>}
          <Stack spacing={2.5}>
            {/* CUSTOMER DETAILS */}
            <Box sx={{ p: 2, borderRadius: 2, border: '1px solid', borderColor: 'divider', bgcolor: 'background.default' }}>
              <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 1.5, flexWrap: 'wrap', gap: 1 }}>
                <Typography variant="subtitle1" fontWeight={700}>{t('jobCard.customerSection')}</Typography>
                <ToggleButtonGroup
                  size="small"
                  exclusive
                  value={custInputMode}
                  onChange={(_, val) => val && setCustInputMode(val)}
                >
                  <ToggleButton value="EXISTING">{t('app.search')}</ToggleButton>
                  <ToggleButton value="NEW"><PersonAdd fontSize="small" sx={{ mr: 0.5 }} />{t('jobCard.addNewCustomerBtn')}</ToggleButton>
                </ToggleButtonGroup>
              </Box>

              {custInputMode === 'EXISTING' ? (
                <Autocomplete
                  options={customers?.content || []}
                  value={selectedCustomer}
                  onChange={(_, val) => {
                    setSelectedCustomer(val);
                    if (val && vehInputMode === 'EXISTING' && selectedVehicle && selectedVehicle.customerId && selectedVehicle.customerId !== val.id) {
                      setOwnershipOverride(false);
                    }
                  }}
                  getOptionLabel={(o) => `${o.fullName} (${o.primaryMobile})${o.incomplete ? ` [${t('jobCard.incompleteProfile')}]` : ''}`}
                  renderInput={(params) => (
                    <TextField {...params} size="small" label={t('jobCard.selectExistingCustomer')} />
                  )}
                />
              ) : (
                <Stack spacing={1.5}>
                  <Grid container spacing={1.5}>
                    <Grid size={{ xs: 12, sm: 6 }}>
                      <TextField
                        label={`${t('customer.fullName')} *`}
                        size="small"
                        fullWidth
                        value={custName}
                        onChange={(e) => setCustName(e.target.value)}
                      />
                    </Grid>
                    <Grid size={{ xs: 12, sm: 6 }}>
                      <TextField
                        label={`${t('customer.primaryMobile')} (${t('jobCard.optional')})`}
                        size="small"
                        fullWidth
                        value={custMobile}
                        onChange={(e) => {
                          setCustMobile(e.target.value);
                          setUseExistingOnDup(false);
                        }}
                      />
                    </Grid>
                  </Grid>

                  {duplicateCustomerMatch && (
                    <Alert
                      severity="warning"
                      action={
                        <Button
                          size="small"
                          color="inherit"
                          variant="outlined"
                          onClick={() => {
                            setCustInputMode('EXISTING');
                            setSelectedCustomer(duplicateCustomerMatch);
                            setUseExistingOnDup(true);
                          }}
                        >
                          {t('jobCard.useExistingCustomer')}
                        </Button>
                      }
                    >
                      {t('jobCard.duplicateMobileTitle')}: <strong>{duplicateCustomerMatch.fullName}</strong> ({duplicateCustomerMatch.primaryMobile})
                    </Alert>
                  )}

                  <FormControlLabel
                    control={<Checkbox size="small" checked={saveCustomerMaster} onChange={(e) => setSaveCustomerMaster(e.target.checked)} />}
                    label={
                      <Typography variant="body2">
                        {saveCustomerMaster ? t('jobCard.saveAsRegisteredCustomer') : t('jobCard.jobCardOnlyCustomerHint')}
                      </Typography>
                    }
                  />

                  <Box>
                    <Button
                      size="small"
                      endIcon={custMoreOpen ? <ExpandLess /> : <ExpandMore />}
                      onClick={() => setCustMoreOpen((v) => !v)}
                    >
                      {t('jobCard.addMoreDetails')}
                    </Button>
                    <Collapse in={custMoreOpen}>
                      <Grid container spacing={1.5} sx={{ mt: 0.5 }}>
                        <Grid size={{ xs: 12, sm: 6 }}>
                          <TextField label={t('customer.altMobile')} size="small" fullWidth value={custAltMobile} onChange={(e) => setCustAltMobile(e.target.value)} />
                        </Grid>
                        <Grid size={{ xs: 12, sm: 6 }}>
                          <TextField label={t('customer.email')} size="small" fullWidth value={custEmail} onChange={(e) => setCustEmail(e.target.value)} />
                        </Grid>
                        <Grid size={{ xs: 12 }}>
                          <TextField label={t('customer.address')} size="small" fullWidth value={custAddress} onChange={(e) => setCustAddress(e.target.value)} />
                        </Grid>
                        <Grid size={{ xs: 12, sm: 4 }}>
                          <TextField label={t('customer.city')} size="small" fullWidth value={custCity} onChange={(e) => setCustCity(e.target.value)} />
                        </Grid>
                        <Grid size={{ xs: 12, sm: 4 }}>
                          <TextField label={t('customer.state')} size="small" fullWidth value={custState} onChange={(e) => setCustState(e.target.value)} />
                        </Grid>
                        <Grid size={{ xs: 12, sm: 4 }}>
                          <TextField
                            label={t('customer.postalCode')}
                            size="small"
                            fullWidth
                            value={custPostalCode}
                            onChange={(e) => {
                              const val = e.target.value;
                              setCustPostalCode(val);
                              const detected = lookupStateFromPostalCode(val);
                              if (detected) {
                                setCustState(detected);
                              }
                            }}
                            helperText={custPostalCode.replace(/\D/g, '').length === 6 && !lookupStateFromPostalCode(custPostalCode) ? 'Enter state manually' : ''}
                          />
                        </Grid>
                        <Grid size={{ xs: 12 }}>
                          <TextField label={t('jobCard.customerNotes')} size="small" fullWidth value={custNotes} onChange={(e) => setCustNotes(e.target.value)} />
                        </Grid>
                      </Grid>
                    </Collapse>
                  </Box>
                </Stack>
              )}
            </Box>

            {/* VEHICLE DETAILS */}
            <Box sx={{ p: 2, borderRadius: 2, border: '1px solid', borderColor: 'divider', bgcolor: 'background.default' }}>
              <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 1.5, flexWrap: 'wrap', gap: 1 }}>
                <Typography variant="subtitle1" fontWeight={700}>{t('jobCard.vehicleSection')}</Typography>
                <ToggleButtonGroup
                  size="small"
                  exclusive
                  value={vehInputMode}
                  onChange={(_, val) => val && setVehInputMode(val)}
                >
                  <ToggleButton value="EXISTING">{t('app.search')}</ToggleButton>
                  <ToggleButton value="NEW"><TwoWheeler fontSize="small" sx={{ mr: 0.5 }} />{t('jobCard.addNewVehicleBtn')}</ToggleButton>
                </ToggleButtonGroup>
              </Box>

              {vehInputMode === 'EXISTING' ? (
                <Stack spacing={1.5}>
                  <Autocomplete
                    options={orderedVehicles}
                    value={selectedVehicle}
                    onChange={(_, val) => {
                      setSelectedVehicle(val);
                      setOwnershipOverride(false);
                      if (val) {
                        setOdometer(String(val.currentOdometer || 0));
                        if (custInputMode === 'EXISTING' && !selectedCustomer && val.customerId) {
                          const owner = (customers?.content || []).find((c) => c.id === val.customerId);
                          if (owner) setSelectedCustomer(owner);
                        }
                      }
                    }}
                    getOptionLabel={(v) =>
                      `${formatVehicleRegNo(v.registrationNumber) || t('jobCard.notRegistered')} — ${v.brandName || ''} ${v.modelName || ''} (${v.customerName || t('jobCard.notRegistered')})`
                    }
                    renderInput={(params) => (
                      <TextField {...params} size="small" label={t('jobCard.selectExistingVehicle')} />
                    )}
                  />
                  {vehicleOwnershipMismatch && (
                    <Alert severity="warning">
                      <Typography variant="body2" fontWeight={600}>
                        {t('jobCard.ownershipMismatchWarning')} ({selectedVehicle?.customerName || 'Other'})
                      </Typography>
                      <FormControlLabel
                        control={<Checkbox size="small" checked={ownershipOverride} onChange={(e) => setOwnershipOverride(e.target.checked)} />}
                        label={<Typography variant="body2">{t('jobCard.overrideOwnershipMismatch')}</Typography>}
                      />
                      {ownershipOverride && (
                        <TextField
                          label={t('jobCard.ownershipMismatchReason')}
                          size="small"
                          fullWidth
                          sx={{ mt: 1 }}
                          value={ownershipReason}
                          onChange={(e) => setOwnershipReason(e.target.value)}
                        />
                      )}
                    </Alert>
                  )}
                </Stack>
              ) : (
                <Stack spacing={1.5}>
                  <Grid container spacing={1.5}>
                    <Grid size={{ xs: 12, sm: 6 }}>
                      <TextField
                        select
                        label={`${t('vehicle.category')}${saveVehicleMaster ? ' *' : ''}`}
                        size="small"
                        fullWidth
                        value={vehCategoryId}
                        onChange={(e) => setVehCategoryId(e.target.value)}
                      >
                        <MenuItem value="">—</MenuItem>
                        {categories?.map((c) => <MenuItem key={c.id} value={c.id}>{c.name}</MenuItem>)}
                      </TextField>
                    </Grid>
                    <Grid size={{ xs: 12, sm: 6 }}>
                      <TextField
                        select
                        label={`${t('vehicle.brand')}${saveVehicleMaster ? ' *' : ''}`}
                        size="small"
                        fullWidth
                        value={vehBrandId}
                        onChange={(e) => {
                          setVehBrandId(e.target.value);
                          setVehModelId('');
                        }}
                      >
                        <MenuItem value="">—</MenuItem>
                        {brands?.map((b) => <MenuItem key={b.id} value={b.id}>{b.name}</MenuItem>)}
                      </TextField>
                    </Grid>
                    <Grid size={{ xs: 12, sm: 6 }}>
                      {models && models.length > 0 ? (
                        <TextField
                          select
                          label={`${t('vehicle.model')} (${t('jobCard.optional')})`}
                          size="small"
                          fullWidth
                          value={vehModelId}
                          onChange={(e) => setVehModelId(e.target.value)}
                        >
                          <MenuItem value="">—</MenuItem>
                          {models
                            .filter((m) => !vehCategoryId || m.categoryId === vehCategoryId)
                            .map((m) => <MenuItem key={m.id} value={m.id}>{m.name}</MenuItem>)}
                        </TextField>
                      ) : (
                        <TextField
                          label={`${t('vehicle.model')} (${t('jobCard.optional')})`}
                          size="small"
                          fullWidth
                          value={vehModelText}
                          onChange={(e) => setVehModelText(e.target.value)}
                        />
                      )}
                    </Grid>
                    <Grid size={{ xs: 12, sm: 6 }}>
                      <TextField
                        label={`${t('vehicle.registrationNumber')} *`}
                        required
                        size="small"
                        fullWidth
                        placeholder="TN 70 D 5313"
                        value={vehRegNo}
                        onChange={(e) => setVehRegNo(e.target.value.toUpperCase())}
                        onBlur={() => setVehRegNo(formatVehicleRegNo(vehRegNo))}
                        helperText={formatVehicleRegNo(vehRegNo) ? `Saved as: ${formatVehicleRegNo(vehRegNo)}` : 'Format: TN 70 D 5313'}
                      />
                    </Grid>
                  </Grid>

                  <FormControlLabel
                    control={<Checkbox size="small" checked={saveVehicleMaster} onChange={(e) => setSaveVehicleMaster(e.target.checked)} />}
                    label={
                      <Typography variant="body2">
                        {saveVehicleMaster ? t('jobCard.saveAsRegisteredVehicle') : t('jobCard.jobCardOnlyVehicleHint')}
                      </Typography>
                    }
                  />

                  <Box>
                    <Button
                      size="small"
                      endIcon={vehMoreOpen ? <ExpandLess /> : <ExpandMore />}
                      onClick={() => setVehMoreOpen((v) => !v)}
                    >
                      {t('jobCard.addMoreVehicleDetails')}
                    </Button>
                    <Collapse in={vehMoreOpen}>
                      <Grid container spacing={1.5} sx={{ mt: 0.5 }}>
                        <Grid size={{ xs: 12, sm: 4 }}>
                          <TextField label={t('vehicle.variant')} size="small" fullWidth value={vehVariant} onChange={(e) => setVehVariant(e.target.value)} />
                        </Grid>
                        <Grid size={{ xs: 12, sm: 4 }}>
                          <TextField label={t('vehicle.year')} type="number" size="small" fullWidth value={vehYear} onChange={(e) => setVehYear(e.target.value)} />
                        </Grid>
                        <Grid size={{ xs: 12, sm: 4 }}>
                          <TextField label={t('vehicle.fuelType')} size="small" fullWidth value={vehFuelType} onChange={(e) => setVehFuelType(e.target.value)} />
                        </Grid>
                        <Grid size={{ xs: 12, sm: 4 }}>
                          <TextField label={t('vehicle.colour')} size="small" fullWidth value={vehColour} onChange={(e) => setVehColour(e.target.value)} />
                        </Grid>
                        <Grid size={{ xs: 12, sm: 4 }}>
                          <TextField label={t('vehicle.vinNumber')} size="small" fullWidth value={vehVin} onChange={(e) => setVehVin(e.target.value)} />
                        </Grid>
                        <Grid size={{ xs: 12, sm: 4 }}>
                          <TextField label={t('vehicle.engineNumber')} size="small" fullWidth value={vehEngineNo} onChange={(e) => setVehEngineNo(e.target.value)} />
                        </Grid>
                        <Grid size={{ xs: 12 }}>
                          <TextField label={t('jobCard.vehicleNotes')} size="small" fullWidth value={vehNotes} onChange={(e) => setVehNotes(e.target.value)} />
                        </Grid>
                      </Grid>
                    </Collapse>
                  </Box>
                </Stack>
              )}
            </Box>

            <Divider />

            {/* VISIT / JOB CARD INTAKE FIELDS */}
            <Grid container spacing={1.5}>
              <Grid size={{ xs: 12, sm: 6 }}>
                <TextField select label={t('jobCard.serviceType')} size="small" fullWidth value={serviceTypeId} onChange={(e) => setServiceTypeId(e.target.value)}>
                  <MenuItem value="">—</MenuItem>
                  {services?.map((s) => <MenuItem key={s.id} value={s.id}>{s.name} ({formatCurrency(s.effectiveLabourPrice)})</MenuItem>)}
                </TextField>
              </Grid>
              <Grid size={{ xs: 12, sm: 6 }}>
                <TextField select label={t('jobCard.assignedMechanic')} size="small" fullWidth value={mechanicId} onChange={(e) => setMechanicId(e.target.value)}>
                  <MenuItem value="">Unassigned</MenuItem>
                  {mechanics?.map((m) => <MenuItem key={m.id} value={m.id}>{m.fullName}</MenuItem>)}
                </TextField>
              </Grid>
              <Grid size={{ xs: 6, sm: 4 }}>
                <TextField label={t('jobCard.odometer')} type="number" size="small" fullWidth value={odometer} onChange={(e) => setOdometer(e.target.value)} />
              </Grid>
              <Grid size={{ xs: 6, sm: 4 }}>
                <TextField select label={t('jobCard.fuelLevel')} size="small" fullWidth value={fuelLevel} onChange={(e) => setFuelLevel(e.target.value)}>
                  <MenuItem value="EMPTY">Empty / Reserve</MenuItem>
                  <MenuItem value="QUARTER">1/4</MenuItem>
                  <MenuItem value="HALF">1/2</MenuItem>
                  <MenuItem value="THREE_QUARTER">3/4</MenuItem>
                  <MenuItem value="FULL">Full</MenuItem>
                </TextField>
              </Grid>
              <Grid size={{ xs: 12, sm: 4 }}>
                <TextField
                  label={t('jobCard.estimatedDelivery')}
                  type="datetime-local"
                  size="small"
                  fullWidth
                  InputLabelProps={{ shrink: true }}
                  value={expectedDelivery}
                  onChange={(e) => setExpectedDelivery(e.target.value)}
                />
              </Grid>
              <Grid size={{ xs: 12, sm: 6 }}>
                <TextField label={t('jobCard.condition')} size="small" fullWidth value={condition} onChange={(e) => setCondition(e.target.value)} />
              </Grid>
              <Grid size={{ xs: 12, sm: 6 }}>
                <TextField label={t('jobCard.existingDamage')} size="small" fullWidth value={existingDamage} onChange={(e) => setExistingDamage(e.target.value)} />
              </Grid>
              <Grid size={{ xs: 12 }}>
                <TextField label={t('jobCard.initialNotes')} size="small" fullWidth multiline rows={2} value={complaint} onChange={(e) => setComplaint(e.target.value)} />
              </Grid>
            </Grid>
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setCreateOpen(false)}>{t('app.cancel')}</Button>
          <Button variant="contained" disabled={!canSubmit} onClick={() => createMutation.mutate()}>
            {t('app.create')}
          </Button>
        </DialogActions>
      </Dialog>
    </Box>
  );
};
