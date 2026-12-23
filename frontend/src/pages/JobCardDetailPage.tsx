import React, { useMemo, useState } from 'react';
import {
  Accordion,
  AccordionDetails,
  AccordionSummary,
  Alert,
  Autocomplete,
  Box,
  Button,
  Card,
  CardContent,
  Checkbox,
  Chip,
  Divider,
  Grid2 as Grid,
  IconButton,
  MenuItem,
  Stack,
  TextField,
  Typography,
} from '@mui/material';
import {
  Add,
  ArrowBack,
  CameraAlt,
  CheckCircle,
  DeleteOutline,
  Download,
  ExpandMore,
  ReceiptLong,
  Share,
} from '@mui/icons-material';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useNavigate, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { apiClient, extractErrorMessage, unwrap } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import {
  downloadAuthorizedPdf,
  formatCurrency,
  formatDateTime,
  formatVehicleRegNo,
  openWhatsappShare,
} from '../utils/format';

interface ComplaintItem {
  id: string;
  complaintText: string;
  severity: string;
  completed: boolean;
  completedAt: string | null;
  createdAt: string;
}

interface PartItem {
  id: string;
  sparePartId: string | null;
  partName: string;
  quantity: number;
  unitPrice: number | null;
  totalAmount: number | null;
  completed: boolean;
  completedAt: string | null;
}

interface LabourItem {
  id: string;
  serviceId: string | null;
  workCategory: 'LABOUR' | 'WELDING' | 'ENGINEERING' | string;
  description: string;
  hours: number;
  unitPrice: number | null;
  totalAmount: number | null;
  completed: boolean;
  completedAt: string | null;
}

interface JobCardDetail {
  summary: {
    id: string;
    jobCardNumber: string;
    customerId: string | null;
    customerName: string;
    customerMobile: string | null;
    vehicleId: string | null;
    registrationNumber: string;
    vehicleName: string;
    odometerReading: number;
    assignedMechanicId: string | null;
    assignedMechanicName: string;
    estimateAmount: number | null;
    approvalStatus: string;
    status: string;
    arrivalAt: string;
  };
  fuelLevel: string | null;
  complaints: ComplaintItem[];
  parts: PartItem[];
  labour: LabourItem[];
  timeline: Array<{ id: string; fromStatus: string | null; toStatus: string; changedByName: string; remarks: string | null; changedAt: string }>;
  attachments: Array<{ id: string; fileName: string; contentType: string; createdAt: string }>;
  partsTotal: number | null;
  weldingTotal: number | null;
  engineeringTotal: number | null;
  labourTotal: number | null;
  grandTotal: number | null;
}

interface SuggestionOption {
  label: string;
  price: number | null;
  catalogId: string | null;
}

interface ItemSuggestions {
  parts: SuggestionOption[];
  welding: SuggestionOption[];
  engineering: SuggestionOption[];
  labour: SuggestionOption[];
}

const SIMPLE_STATUS_STEPS = [
  { key: 'VEHICLE_RECEIVED', labelKey: 'jobCard.statuses.VEHICLE_RECEIVED' },
  { key: 'REPAIR_IN_PROGRESS', labelKey: 'jobCard.statuses.REPAIR_IN_PROGRESS' },
  { key: 'READY_FOR_DELIVERY', labelKey: 'jobCard.statuses.READY_FOR_DELIVERY' },
  { key: 'DELIVERED', labelKey: 'jobCard.statuses.DELIVERED' },
];

const NEXT_STATUS_MAP: Record<string, string | null> = {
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

function normalizeActiveStep(status: string): string {
  if (['DRAFT', 'VEHICLE_RECEIVED', 'INSPECTION_PENDING'].includes(status)) return 'VEHICLE_RECEIVED';
  if (['READY_FOR_DELIVERY'].includes(status)) return 'READY_FOR_DELIVERY';
  if (status === 'DELIVERED') return 'DELIVERED';
  if (status === 'CANCELLED') return 'CANCELLED';
  return 'REPAIR_IN_PROGRESS';
}

export const JobCardDetailPage: React.FC = () => {
  const { id } = useParams<{ id: string }>();
  const { t } = useTranslation();
  const { hasPermission } = useAuth();
  const navigate = useNavigate();
  const qc = useQueryClient();

  const [errorMsg, setErrorMsg] = useState('');

  // Quick-add form states
  const [complaintText, setComplaintText] = useState('');

  const [partName, setPartName] = useState('');
  const [partQty, setPartQty] = useState('1');
  const [partPrice, setPartPrice] = useState('');

  const [weldingOpen, setWeldingOpen] = useState(false);
  const [weldingDesc, setWeldingDesc] = useState('');
  const [weldingPrice, setWeldingPrice] = useState('');

  const [engineeringOpen, setEngineeringOpen] = useState(false);
  const [engineeringDesc, setEngineeringDesc] = useState('');
  const [engineeringPrice, setEngineeringPrice] = useState('');

  const [labourDesc, setLabourDesc] = useState('');
  const [labourPrice, setLabourPrice] = useState('');

  const canEdit = hasPermission('JOBCARD_UPDATE') || hasPermission('REPAIR_WRITE') || hasPermission('JOBCARD_CREATE');

  const { data: detail, isLoading } = useQuery({
    queryKey: ['job-card', id],
    queryFn: async () => unwrap<JobCardDetail>(await apiClient.get(`/job-cards/${id}`)),
    enabled: Boolean(id),
  });

  const { data: suggestions } = useQuery({
    queryKey: ['job-card-suggestions'],
    queryFn: async () => unwrap<ItemSuggestions>(await apiClient.get('/job-cards/suggestions')),
    enabled: canEdit,
  });

  const { data: mechanics } = useQuery({
    queryKey: ['mech-list'],
    queryFn: async () => unwrap<Array<{ id: string; fullName: string }>>(await apiClient.get('/employees?role=MECHANIC')),
    enabled: hasPermission('JOBCARD_UPDATE'),
  });

  const invalidate = () => {
    qc.invalidateQueries({ queryKey: ['job-card', id] });
    qc.invalidateQueries({ queryKey: ['job-cards'] });
    qc.invalidateQueries({ queryKey: ['dashboard'] });
    qc.invalidateQueries({ queryKey: ['dashboard-jobs'] });
    qc.invalidateQueries({ queryKey: ['job-card-suggestions'] });
  };

  const act = useMutation({
    mutationFn: async (fn: () => Promise<unknown>) => fn(),
    onSuccess: () => {
      setErrorMsg('');
      invalidate();
    },
    onError: (err) => setErrorMsg(extractErrorMessage(err)),
  });

  const handlePhotoUpload = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file || !id) return;
    const fd = new FormData();
    fd.append('entityType', 'JOB_CARD');
    fd.append('entityId', id);
    fd.append('file', file);
    act.mutate(() => apiClient.post('/attachments', fd));
  };

  const weldingItems = useMemo(
    () => (detail?.labour || []).filter((l) => (l.workCategory || '').toUpperCase() === 'WELDING'),
    [detail?.labour]
  );
  const engineeringItems = useMemo(
    () => (detail?.labour || []).filter((l) => (l.workCategory || '').toUpperCase() === 'ENGINEERING'),
    [detail?.labour]
  );
  const labourItems = useMemo(
    () => (detail?.labour || []).filter((l) => !l.workCategory || (l.workCategory || '').toUpperCase() === 'LABOUR'),
    [detail?.labour]
  );

  if (isLoading || !detail) {
    return <Typography>{t('app.loading')}</Typography>;
  }

  const s = detail.summary;
  const formattedReg = formatVehicleRegNo(s.registrationNumber) || s.registrationNumber;
  const activeStep = normalizeActiveStep(s.status);
  const nextStatus = NEXT_STATUS_MAP[s.status];
  const isClosed = s.status === 'DELIVERED' || s.status === 'CANCELLED';

  const pendingComplaints = detail.complaints.filter((c) => !c.completed);
  const finishedComplaints = detail.complaints.filter((c) => c.completed);

  const pendingParts = detail.parts.filter((p) => !p.completed);
  const finishedParts = detail.parts.filter((p) => p.completed);

  const pendingWelding = weldingItems.filter((w) => !w.completed);
  const finishedWelding = weldingItems.filter((w) => w.completed);

  const pendingEngineering = engineeringItems.filter((e) => !e.completed);
  const finishedEngineering = engineeringItems.filter((e) => e.completed);

  const pendingLabour = labourItems.filter((l) => !l.completed);
  const finishedLabour = labourItems.filter((l) => l.completed);

  const finishedCount =
    finishedComplaints.length +
    finishedParts.length +
    finishedWelding.length +
    finishedEngineering.length +
    finishedLabour.length;

  const partsSum = detail.partsTotal ?? detail.parts.reduce((acc, p) => acc + (p.totalAmount || 0), 0);
  const weldingSum = detail.weldingTotal ?? weldingItems.reduce((acc, w) => acc + (w.totalAmount || 0), 0);
  const engineeringSum = detail.engineeringTotal ?? engineeringItems.reduce((acc, e) => acc + (e.totalAmount || 0), 0);
  const labourSum = detail.labourTotal ?? labourItems.reduce((acc, l) => acc + (l.totalAmount || 0), 0);
  const totalSum = detail.grandTotal ?? partsSum + weldingSum + engineeringSum + labourSum;

  const shareText = [
    `VehicleCare 360 - Service Bill`,
    `Job Card: ${s.jobCardNumber}`,
    `Vehicle: ${formattedReg}`,
    `Status: ${t(`jobCard.statuses.${s.status}`, s.status)}`,
    partsSum > 0 ? `Spare Parts: ${formatCurrency(partsSum)}` : null,
    weldingSum > 0 ? `Welding Work: ${formatCurrency(weldingSum)}` : null,
    engineeringSum > 0 ? `Engineering / Lathe: ${formatCurrency(engineeringSum)}` : null,
    labourSum > 0 ? `Labour: ${formatCurrency(labourSum)}` : null,
    `Total: ${formatCurrency(totalSum)}`,
  ]
    .filter(Boolean)
    .join('\n');

  const renderWorkCard = (
    title: string,
    category: 'WELDING' | 'ENGINEERING' | 'LABOUR',
    pending: LabourItem[],
    allCount: number,
    options: SuggestionOption[],
    descVal: string,
    setDescVal: (v: string) => void,
    priceVal: string,
    setPriceVal: (v: string) => void,
    optionalLabel?: string
  ) => (
    <Card>
      <CardContent>
        <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 1 }}>
          <Stack direction="row" spacing={1} alignItems="center">
            <Typography variant="subtitle1" fontWeight={700}>{title}</Typography>
            {optionalLabel && (
              <Chip label={optionalLabel} size="small" variant="outlined" />
            )}
          </Stack>
          <Typography variant="caption" color="text.secondary">
            {pending.length} pending{allCount > pending.length ? ` • ${allCount - pending.length} done` : ''}
          </Typography>
        </Box>

        <Stack spacing={1} sx={{ mb: canEdit ? 1.5 : 0 }}>
          {pending.map((item) => (
            <Box
              key={item.id}
              onClick={() => canEdit && act.mutate(() => apiClient.patch(`/job-cards/${s.id}/labour/${item.id}`, { completed: true }))}
              sx={{
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'space-between',
                px: 1,
                py: 0.5,
                borderRadius: 2,
                bgcolor: '#F8FAFC',
                border: '1px solid rgba(15, 23, 42, 0.08)',
                cursor: canEdit ? 'pointer' : 'default',
              }}
            >
              <Stack direction="row" spacing={1} alignItems="center" sx={{ minWidth: 0 }}>
                <Checkbox size="small" checked={false} />
                <Typography variant="body2" fontWeight={600} noWrap>{item.description}</Typography>
              </Stack>
              <Stack direction="row" spacing={0.5} alignItems="center" onClick={(e) => e.stopPropagation()}>
                {item.totalAmount !== null && (
                  <Typography variant="body2" fontWeight={700} color="primary.main">
                    {formatCurrency(item.totalAmount)}
                  </Typography>
                )}
                {canEdit && (
                  <IconButton
                    size="small"
                    color="error"
                    onClick={() => act.mutate(() => apiClient.delete(`/job-cards/${s.id}/labour/${item.id}`))}
                  >
                    <DeleteOutline fontSize="small" />
                  </IconButton>
                )}
              </Stack>
            </Box>
          ))}
        </Stack>

        {canEdit && (
          <Grid container spacing={1} alignItems="center">
            <Grid size={{ xs: 12, sm: 6 }}>
              <Autocomplete
                freeSolo
                size="small"
                options={options}
                inputValue={descVal}
                getOptionLabel={(opt) => (typeof opt === 'string' ? opt : opt.label)}
                onInputChange={(_, val) => setDescVal(val)}
                onChange={(_, val) => {
                  if (val && typeof val !== 'string') {
                    setDescVal(val.label);
                    if (val.price !== null && val.price !== undefined) {
                      setPriceVal(String(val.price));
                    }
                  } else if (typeof val === 'string') {
                    setDescVal(val);
                  }
                }}
                renderInput={(params) => (
                  <TextField {...params} size="small" placeholder={`Type ${title.toLowerCase()}...`} />
                )}
              />
            </Grid>
            <Grid size={{ xs: 6, sm: 3 }}>
              <TextField
                size="small"
                type="number"
                fullWidth
                placeholder="Price (₹)"
                value={priceVal}
                onChange={(e) => setPriceVal(e.target.value)}
              />
            </Grid>
            <Grid size={{ xs: 6, sm: 3 }}>
              <Button
                fullWidth
                variant="outlined"
                startIcon={<Add />}
                disabled={!descVal.trim()}
                onClick={() =>
                  act.mutate(async () => {
                    await apiClient.post(`/job-cards/${s.id}/labour`, {
                      workCategory: category,
                      description: descVal.trim(),
                      hours: 1,
                      unitPrice: priceVal ? parseFloat(priceVal) : 0,
                    });
                    setDescVal('');
                    setPriceVal('');
                  })
                }
              >
                Add
              </Button>
            </Grid>
          </Grid>
        )}
      </CardContent>
    </Card>
  );

  return (
    <Box>
      {/* Simple Top Header */}
      <Card sx={{ mb: 2 }}>
        <CardContent>
          <Stack direction="row" spacing={1} alignItems="center" justifyContent="space-between" flexWrap="wrap" gap={1}>
            <Stack direction="row" spacing={1} alignItems="center" flexWrap="wrap">
              <IconButton size="small" onClick={() => navigate('/job-cards')}>
                <ArrowBack />
              </IconButton>
              <Chip label={s.jobCardNumber} size="small" color="primary" sx={{ fontWeight: 700 }} />
              <Typography variant="h6" fontWeight={700}>{formattedReg}</Typography>
              <Chip
                label={t(`jobCard.statuses.${s.status}`, s.status)}
                color={s.status === 'DELIVERED' || s.status === 'READY_FOR_DELIVERY' ? 'success' : 'info'}
                size="small"
              />
            </Stack>
            <Typography variant="body2" color="text.secondary">
              {s.customerName}{s.customerMobile ? ` (${s.customerMobile})` : ''}
              {s.vehicleName ? ` • ${s.vehicleName}` : ''}
            </Typography>
          </Stack>

          {/* Simple Water-Wash-style Status Progression */}
          {hasPermission('JOBCARD_UPDATE') && !isClosed && (
            <Stack spacing={1.5} sx={{ mt: 2 }}>
              <Stack direction="row" spacing={1} flexWrap="wrap" gap={1}>
                {SIMPLE_STATUS_STEPS.map((step) => {
                  const selected = activeStep === step.key;
                  return (
                    <Chip
                      key={step.key}
                      label={t(step.labelKey)}
                      color={selected ? (step.key === 'DELIVERED' || step.key === 'READY_FOR_DELIVERY' ? 'success' : 'primary') : 'default'}
                      variant={selected ? 'filled' : 'outlined'}
                      onClick={() => {
                        if (step.key !== s.status) {
                          act.mutate(() => apiClient.patch(`/job-cards/${s.id}/status`, { status: step.key }));
                        }
                      }}
                      sx={{ fontWeight: selected ? 700 : 500, cursor: 'pointer' }}
                    />
                  );
                })}
              </Stack>
              {nextStatus && (
                <Button
                  variant="contained"
                  fullWidth
                  onClick={() => act.mutate(() => apiClient.patch(`/job-cards/${s.id}/status`, { status: nextStatus }))}
                >
                  → {t(`jobCard.statuses.${nextStatus}`, nextStatus)}
                </Button>
              )}
            </Stack>
          )}
        </CardContent>
      </Card>

      {errorMsg && <Alert severity="error" sx={{ mb: 2 }}>{errorMsg}</Alert>}

      <Stack spacing={2}>
        {/* 1. Customer Complaints */}
        <Card>
          <CardContent>
            <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 1 }}>
              <Typography variant="subtitle1" fontWeight={700}>{t('vehicle.complaints')}</Typography>
              <Typography variant="caption" color="text.secondary">
                {pendingComplaints.length} pending{finishedComplaints.length > 0 ? ` • ${finishedComplaints.length} done` : ''}
              </Typography>
            </Box>

            <Stack spacing={1} sx={{ mb: canEdit ? 1.5 : 0 }}>
              {pendingComplaints.map((c) => (
                <Box
                  key={c.id}
                  onClick={() => canEdit && act.mutate(() => apiClient.patch(`/job-cards/${s.id}/complaints/${c.id}`, { completed: true }))}
                  sx={{
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'space-between',
                    px: 1,
                    py: 0.5,
                    borderRadius: 2,
                    bgcolor: '#FFFBEB',
                    border: '1px solid rgba(217, 119, 6, 0.25)',
                    cursor: canEdit ? 'pointer' : 'default',
                  }}
                >
                  <Stack direction="row" spacing={1} alignItems="center" sx={{ minWidth: 0 }}>
                    <Checkbox size="small" checked={false} />
                    <Typography variant="body2" fontWeight={600}>{c.complaintText}</Typography>
                  </Stack>
                  {canEdit && (
                    <IconButton
                      size="small"
                      color="error"
                      onClick={(e) => {
                        e.stopPropagation();
                        act.mutate(() => apiClient.delete(`/job-cards/${s.id}/complaints/${c.id}`));
                      }}
                    >
                      <DeleteOutline fontSize="small" />
                    </IconButton>
                  )}
                </Box>
              ))}
              {pendingComplaints.length === 0 && (
                <Typography variant="caption" color="text.secondary">
                  {detail.complaints.length > 0 ? 'All complaints finished!' : 'No complaints added yet.'}
                </Typography>
              )}
            </Stack>

            {canEdit && (
              <Stack direction="row" spacing={1}>
                <TextField
                  size="small"
                  fullWidth
                  placeholder={t('jobCard.addComplaint')}
                  value={complaintText}
                  onChange={(e) => setComplaintText(e.target.value)}
                />
                <Button
                  variant="outlined"
                  startIcon={<Add />}
                  disabled={!complaintText.trim()}
                  onClick={() =>
                    act.mutate(async () => {
                      await apiClient.post(`/job-cards/${s.id}/complaints`, { complaintText: complaintText.trim(), severity: 'MEDIUM' });
                      setComplaintText('');
                    })
                  }
                >
                  Add
                </Button>
              </Stack>
            )}
          </CardContent>
        </Card>

        {/* 2. Spare Parts */}
        <Card>
          <CardContent>
            <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 1 }}>
              <Stack direction="row" spacing={1} alignItems="center">
                <Typography variant="subtitle1" fontWeight={700}>{t('jobCard.spareParts')}</Typography>
                <Chip label={t('jobCard.optional')} size="small" variant="outlined" />
              </Stack>
              <Typography variant="caption" color="text.secondary">
                {pendingParts.length} pending{finishedParts.length > 0 ? ` • ${finishedParts.length} done` : ''}
              </Typography>
            </Box>

            <Stack spacing={1} sx={{ mb: canEdit ? 1.5 : 0 }}>
              {pendingParts.map((p) => (
                <Box
                  key={p.id}
                  onClick={() => canEdit && act.mutate(() => apiClient.patch(`/job-cards/${s.id}/parts/${p.id}`, { completed: true }))}
                  sx={{
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'space-between',
                    px: 1,
                    py: 0.5,
                    borderRadius: 2,
                    bgcolor: '#F8FAFC',
                    border: '1px solid rgba(15, 23, 42, 0.08)',
                    cursor: canEdit ? 'pointer' : 'default',
                  }}
                >
                  <Stack direction="row" spacing={1} alignItems="center" sx={{ minWidth: 0 }}>
                    <Checkbox size="small" checked={false} />
                    <Box sx={{ minWidth: 0 }}>
                      <Typography variant="body2" fontWeight={600} noWrap>{p.partName}</Typography>
                      <Typography variant="caption" color="text.secondary">
                        Qty {p.quantity}{p.unitPrice !== null ? ` × ${formatCurrency(p.unitPrice)}` : ''}
                      </Typography>
                    </Box>
                  </Stack>
                  <Stack direction="row" spacing={0.5} alignItems="center" onClick={(e) => e.stopPropagation()}>
                    {p.totalAmount !== null && (
                      <Typography variant="body2" fontWeight={700} color="primary.main">
                        {formatCurrency(p.totalAmount)}
                      </Typography>
                    )}
                    {canEdit && (
                      <IconButton
                        size="small"
                        color="error"
                        onClick={() => act.mutate(() => apiClient.delete(`/job-cards/${s.id}/parts/${p.id}`))}
                      >
                        <DeleteOutline fontSize="small" />
                      </IconButton>
                    )}
                  </Stack>
                </Box>
              ))}
            </Stack>

            {canEdit && (
              <Grid container spacing={1} alignItems="center">
                <Grid size={{ xs: 12, sm: 5 }}>
                  <Autocomplete
                    freeSolo
                    size="small"
                    options={suggestions?.parts || []}
                    inputValue={partName}
                    getOptionLabel={(opt) => (typeof opt === 'string' ? opt : opt.label)}
                    onInputChange={(_, val) => setPartName(val)}
                    onChange={(_, val) => {
                      if (val && typeof val !== 'string') {
                        setPartName(val.label);
                        if (val.price !== null && val.price !== undefined) {
                          setPartPrice(String(val.price));
                        }
                      } else if (typeof val === 'string') {
                        setPartName(val);
                      }
                    }}
                    renderInput={(params) => (
                      <TextField {...params} size="small" placeholder="Type spare part name..." />
                    )}
                  />
                </Grid>
                <Grid size={{ xs: 4, sm: 2 }}>
                  <TextField
                    size="small"
                    type="number"
                    fullWidth
                    label="Qty"
                    value={partQty}
                    onChange={(e) => setPartQty(e.target.value)}
                  />
                </Grid>
                <Grid size={{ xs: 4, sm: 3 }}>
                  <TextField
                    size="small"
                    type="number"
                    fullWidth
                    placeholder="Price (₹)"
                    value={partPrice}
                    onChange={(e) => setPartPrice(e.target.value)}
                  />
                </Grid>
                <Grid size={{ xs: 4, sm: 2 }}>
                  <Button
                    fullWidth
                    variant="outlined"
                    startIcon={<Add />}
                    disabled={!partName.trim()}
                    onClick={() =>
                      act.mutate(async () => {
                        await apiClient.post(`/job-cards/${s.id}/parts`, {
                          sparePartId: null,
                          partName: partName.trim(),
                          quantity: parseFloat(partQty || '1'),
                          unitPrice: partPrice ? parseFloat(partPrice) : 0,
                        });
                        setPartName('');
                        setPartQty('1');
                        setPartPrice('');
                      })
                    }
                  >
                    Add
                  </Button>
                </Grid>
              </Grid>
            )}
          </CardContent>
        </Card>

        {/* 3. Optional Welding Work */}
        {weldingItems.length > 0 || weldingOpen ? (
          renderWorkCard(
            t('jobCard.weldingWork'),
            'WELDING',
            pendingWelding,
            weldingItems.length,
            suggestions?.welding || [],
            weldingDesc,
            setWeldingDesc,
            weldingPrice,
            setWeldingPrice,
            t('jobCard.optional')
          )
        ) : (
          canEdit && (
            <Button variant="outlined" size="small" startIcon={<Add />} onClick={() => setWeldingOpen(true)} sx={{ alignSelf: 'flex-start' }}>
              + {t('jobCard.weldingWork')} ({t('jobCard.optional')})
            </Button>
          )
        )}

        {/* 4. Optional Engineering / Lathe Work */}
        {engineeringItems.length > 0 || engineeringOpen ? (
          renderWorkCard(
            t('jobCard.engineeringWork'),
            'ENGINEERING',
            pendingEngineering,
            engineeringItems.length,
            suggestions?.engineering || [],
            engineeringDesc,
            setEngineeringDesc,
            engineeringPrice,
            setEngineeringPrice,
            t('jobCard.optional')
          )
        ) : (
          canEdit && (
            <Button variant="outlined" size="small" startIcon={<Add />} onClick={() => setEngineeringOpen(true)} sx={{ alignSelf: 'flex-start' }}>
              + {t('jobCard.engineeringWork')} ({t('jobCard.optional')})
            </Button>
          )
        )}

        {/* 5. Labour */}
        {renderWorkCard(
          t('jobCard.labourWork'),
          'LABOUR',
          pendingLabour,
          labourItems.length,
          suggestions?.labour || [],
          labourDesc,
          setLabourDesc,
          labourPrice,
          setLabourPrice,
          t('jobCard.optional')
        )}

        {/* 6. Finished Work (all ticked items) */}
        <Card sx={{ borderLeft: '4px solid #16A34A' }}>
          <CardContent>
            <Stack direction="row" spacing={1} alignItems="center" sx={{ mb: 1 }}>
              <CheckCircle color="success" fontSize="small" />
              <Typography variant="subtitle1" fontWeight={700} color="success.main">
                {t('jobCard.finishedWork')} ({finishedCount})
              </Typography>
            </Stack>
            {finishedCount === 0 ? (
              <Typography variant="caption" color="text.secondary">
                Tick any complaint, part, or work item above to move it here.
              </Typography>
            ) : (
              <Stack spacing={1}>
                {finishedComplaints.map((c) => (
                  <Box
                    key={`fc-${c.id}`}
                    onClick={() => canEdit && act.mutate(() => apiClient.patch(`/job-cards/${s.id}/complaints/${c.id}`, { completed: false }))}
                    sx={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', px: 1, py: 0.5, borderRadius: 2, bgcolor: '#F0FDF4', cursor: canEdit ? 'pointer' : 'default' }}
                  >
                    <Stack direction="row" spacing={1} alignItems="center">
                      <Checkbox size="small" checked color="success" />
                      <Chip label="Complaint" size="small" color="success" variant="outlined" />
                      <Typography variant="body2" sx={{ textDecoration: 'line-through', color: 'text.secondary' }}>{c.complaintText}</Typography>
                    </Stack>
                  </Box>
                ))}
                {finishedParts.map((p) => (
                  <Box
                    key={`fp-${p.id}`}
                    onClick={() => canEdit && act.mutate(() => apiClient.patch(`/job-cards/${s.id}/parts/${p.id}`, { completed: false }))}
                    sx={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', px: 1, py: 0.5, borderRadius: 2, bgcolor: '#F0FDF4', cursor: canEdit ? 'pointer' : 'default' }}
                  >
                    <Stack direction="row" spacing={1} alignItems="center">
                      <Checkbox size="small" checked color="success" />
                      <Chip label="Part" size="small" color="success" variant="outlined" />
                      <Typography variant="body2" sx={{ textDecoration: 'line-through', color: 'text.secondary' }}>{p.partName} (×{p.quantity})</Typography>
                    </Stack>
                    {p.totalAmount !== null && (
                      <Typography variant="body2" fontWeight={600} color="success.main">{formatCurrency(p.totalAmount)}</Typography>
                    )}
                  </Box>
                ))}
                {[...finishedWelding, ...finishedEngineering, ...finishedLabour].map((l) => (
                  <Box
                    key={`fl-${l.id}`}
                    onClick={() => canEdit && act.mutate(() => apiClient.patch(`/job-cards/${s.id}/labour/${l.id}`, { completed: false }))}
                    sx={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', px: 1, py: 0.5, borderRadius: 2, bgcolor: '#F0FDF4', cursor: canEdit ? 'pointer' : 'default' }}
                  >
                    <Stack direction="row" spacing={1} alignItems="center">
                      <Checkbox size="small" checked color="success" />
                      <Chip
                        label={l.workCategory === 'WELDING' ? 'Welding' : l.workCategory === 'ENGINEERING' ? 'Lathe' : 'Labour'}
                        size="small"
                        color="success"
                        variant="outlined"
                      />
                      <Typography variant="body2" sx={{ textDecoration: 'line-through', color: 'text.secondary' }}>{l.description}</Typography>
                    </Stack>
                    {l.totalAmount !== null && (
                      <Typography variant="body2" fontWeight={600} color="success.main">{formatCurrency(l.totalAmount)}</Typography>
                    )}
                  </Box>
                ))}
              </Stack>
            )}
          </CardContent>
        </Card>

        {/* 7. Bill Summary (NO GST) */}
        <Card sx={{ borderTop: '4px solid #0B1F3A' }}>
          <CardContent>
            <Typography variant="h6" fontWeight={700} gutterBottom>{t('jobCard.billSummary')}</Typography>
            <Stack spacing={0.75} sx={{ mb: 1.5 }}>
              {partsSum > 0 && (
                <Box sx={{ display: 'flex', justifyContent: 'space-between' }}>
                  <Typography variant="body2">{t('jobCard.spareParts')}</Typography>
                  <Typography variant="body2" fontWeight={600}>{formatCurrency(partsSum)}</Typography>
                </Box>
              )}
              {weldingSum > 0 && (
                <Box sx={{ display: 'flex', justifyContent: 'space-between' }}>
                  <Typography variant="body2">{t('jobCard.weldingWork')}</Typography>
                  <Typography variant="body2" fontWeight={600}>{formatCurrency(weldingSum)}</Typography>
                </Box>
              )}
              {engineeringSum > 0 && (
                <Box sx={{ display: 'flex', justifyContent: 'space-between' }}>
                  <Typography variant="body2">{t('jobCard.engineeringWork')}</Typography>
                  <Typography variant="body2" fontWeight={600}>{formatCurrency(engineeringSum)}</Typography>
                </Box>
              )}
              {labourSum > 0 && (
                <Box sx={{ display: 'flex', justifyContent: 'space-between' }}>
                  <Typography variant="body2">{t('jobCard.labourWork')}</Typography>
                  <Typography variant="body2" fontWeight={600}>{formatCurrency(labourSum)}</Typography>
                </Box>
              )}
            </Stack>
            <Divider sx={{ my: 1 }} />
            <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 2 }}>
              <Typography variant="h6" fontWeight={700}>{t('app.total')}</Typography>
              <Typography variant="h5" fontWeight={800} color="primary.main">
                {formatCurrency(totalSum)}
              </Typography>
            </Box>

            <Stack direction="row" spacing={1} flexWrap="wrap" gap={1}>
              <Button
                variant="contained"
                startIcon={<Download />}
                onClick={() => downloadAuthorizedPdf(`/job-cards/${s.id}/bill-pdf`, `${s.jobCardNumber}-BILL.pdf`)}
              >
                {t('jobCard.downloadBill')}
              </Button>
              <Button
                variant="outlined"
                color="success"
                startIcon={<Share />}
                onClick={() => openWhatsappShare(s.customerMobile, shareText)}
              >
                {t('app.shareWhatsapp')}
              </Button>
              {hasPermission('INVOICE_ISSUE') && totalSum > 0 && (
                <Button
                  variant="outlined"
                  color="secondary"
                  startIcon={<ReceiptLong />}
                  onClick={() =>
                    act.mutate(async () => {
                      const inv = unwrap<{ id: string }>(
                        await apiClient.post('/invoices', { jobCardId: s.id, invoiceType: 'NON_GST_BILL' })
                      );
                      navigate(`/invoices?highlight=${inv.id}`);
                    })
                  }
                >
                  Save to Billing
                </Button>
              )}
            </Stack>
          </CardContent>
        </Card>

        {/* 8. Optional Collapsed More Details */}
        <Accordion>
          <AccordionSummary expandIcon={<ExpandMore />}>
            <Typography variant="subtitle2" fontWeight={600}>More Details (Mechanic, Photos, History)</Typography>
          </AccordionSummary>
          <AccordionDetails>
            <Stack spacing={2}>
              {hasPermission('JOBCARD_UPDATE') && mechanics && (
                <TextField
                  select
                  size="small"
                  label={t('jobCard.assignedMechanic')}
                  value={s.assignedMechanicId || ''}
                  onChange={(e) => act.mutate(() => apiClient.patch(`/job-cards/${s.id}/assign-mechanic`, { mechanicId: e.target.value }))}
                >
                  {mechanics.map((m) => <MenuItem key={m.id} value={m.id}>{m.fullName}</MenuItem>)}
                </TextField>
              )}

              <Box>
                <Typography variant="subtitle2" gutterBottom>{t('jobCard.photos')}</Typography>
                <Button variant="outlined" component="label" size="small" startIcon={<CameraAlt />}>
                  {t('jobCard.uploadPhoto')}
                  <input type="file" hidden accept="image/*,.pdf" capture="environment" onChange={handlePhotoUpload} />
                </Button>
                <Stack spacing={0.5} sx={{ mt: 1 }}>
                  {detail.attachments.map((att) => (
                    <Button
                      key={att.id}
                      size="small"
                      sx={{ justifyContent: 'flex-start' }}
                      onClick={() => downloadAuthorizedPdf(`/attachments/${att.id}/download`, att.fileName)}
                    >
                      {att.fileName}
                    </Button>
                  ))}
                </Stack>
              </Box>

              <Box>
                <Typography variant="subtitle2" gutterBottom>{t('jobCard.timeline')}</Typography>
                <Stack spacing={0.75}>
                  {detail.timeline.map((tl) => (
                    <Box key={tl.id} sx={{ borderLeft: '3px solid #0F2942', pl: 1.25 }}>
                      <Typography variant="caption" fontWeight={700}>{t(`jobCard.statuses.${tl.toStatus}`, tl.toStatus)}</Typography>
                      <Typography variant="caption" color="text.secondary" display="block">
                        {tl.changedByName} • {formatDateTime(tl.changedAt)}
                      </Typography>
                    </Box>
                  ))}
                </Stack>
              </Box>
            </Stack>
          </AccordionDetails>
        </Accordion>
      </Stack>
    </Box>
  );
};
