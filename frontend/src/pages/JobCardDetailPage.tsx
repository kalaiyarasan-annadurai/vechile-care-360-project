import React, { useState } from 'react';
import {
  Alert,
  Autocomplete,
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
  Grid2 as Grid,
  MenuItem,
  Stack,
  TextField,
  ToggleButton,
  ToggleButtonGroup,
  Typography,
} from '@mui/material';
import { ArrowBack, CameraAlt, Download, Link as LinkIcon, ReceiptLong, Share } from '@mui/icons-material';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useNavigate, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { apiClient, extractErrorMessage, unwrap } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { downloadAuthorizedPdf, formatCurrency, formatDateTime, openWhatsappShare } from '../utils/format';

interface JobCardDetail {
  summary: {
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
    assignedMechanicId: string | null;
    assignedMechanicName: string;
    estimateAmount: number | null;
    approvalStatus: string;
    status: string;
    arrivalAt: string;
  };
  fuelLevel: string | null;
  vehicleCondition: string | null;
  existingDamage: string | null;
  initialInspectionNotes: string | null;
  estimatedDeliveryAt: string | null;
  approvedByName: string | null;
  approvedAt: string | null;
  ownershipMismatchOverride: boolean;
  ownershipMismatchReason: string | null;
  customerSnapshot: {
    fullName: string | null;
    primaryMobile: string | null;
    altMobile: string | null;
    email: string | null;
    address: string | null;
    city: string | null;
    state: string | null;
    postalCode: string | null;
    notes: string | null;
  } | null;
  vehicleSnapshot: {
    categoryId: string | null;
    categoryName: string | null;
    brandId: string | null;
    brandName: string | null;
    modelId: string | null;
    modelName: string | null;
    registrationNumber: string | null;
    variant: string | null;
    manufacturingYear: number | null;
    fuelType: string | null;
    colour: string | null;
    vinNumber: string | null;
    engineNumber: string | null;
  } | null;
  complaints: Array<{ id: string; complaintText: string; severity: string; createdAt: string }>;
  inspections: Array<{ id: string; findings: string; inspectorName: string; inspectedAt: string }>;
  diagnoses: Array<{ id: string; versionNumber: number; parentDiagnosisId: string | null; title: string; details: string; confidenceStatus: string; diagnosedByName: string; diagnosedAt: string }>;
  repairs: Array<{ id: string; description: string; qualityCheckNotes: string | null; warrantyInfo: string | null; mechanicName: string; completedAt: string | null }>;
  parts: Array<{ id: string; partName: string; quantity: number; unitPrice: number | null; totalAmount: number | null }>;
  labour: Array<{ id: string; description: string; hours: number; unitPrice: number | null; totalAmount: number | null }>;
  timeline: Array<{ id: string; fromStatus: string | null; toStatus: string; changedByName: string; remarks: string | null; changedAt: string }>;
  attachments: Array<{ id: string; fileName: string; contentType: string; createdAt: string }>;
}

const NEXT_STATUS_OPTIONS: Record<string, string[]> = {
  DRAFT: ['VEHICLE_RECEIVED', 'INSPECTION_PENDING', 'CANCELLED'],
  VEHICLE_RECEIVED: ['INSPECTION_PENDING', 'DIAGNOSIS_IN_PROGRESS', 'ESTIMATE_PENDING', 'CANCELLED'],
  INSPECTION_PENDING: ['DIAGNOSIS_IN_PROGRESS', 'ESTIMATE_PENDING', 'WAITING_FOR_CUSTOMER_APPROVAL', 'CANCELLED'],
  DIAGNOSIS_IN_PROGRESS: ['ESTIMATE_PENDING', 'WAITING_FOR_CUSTOMER_APPROVAL', 'APPROVED', 'REPAIR_IN_PROGRESS', 'CANCELLED'],
  ESTIMATE_PENDING: ['WAITING_FOR_CUSTOMER_APPROVAL', 'APPROVED', 'CANCELLED'],
  WAITING_FOR_CUSTOMER_APPROVAL: ['APPROVED', 'ESTIMATE_PENDING', 'CANCELLED'],
  APPROVED: ['REPAIR_IN_PROGRESS', 'WAITING_FOR_PARTS', 'QUALITY_CHECK', 'CANCELLED'],
  REPAIR_IN_PROGRESS: ['WAITING_FOR_PARTS', 'QUALITY_CHECK', 'READY_FOR_DELIVERY', 'CANCELLED'],
  WAITING_FOR_PARTS: ['REPAIR_IN_PROGRESS', 'QUALITY_CHECK', 'CANCELLED'],
  QUALITY_CHECK: ['REPAIR_IN_PROGRESS', 'READY_FOR_DELIVERY', 'CANCELLED'],
  READY_FOR_DELIVERY: ['DELIVERED', 'QUALITY_CHECK'],
  DELIVERED: [],
  CANCELLED: [],
};

export const JobCardDetailPage: React.FC = () => {
  const { id } = useParams<{ id: string }>();
  const { t } = useTranslation();
  const { hasPermission } = useAuth();
  const navigate = useNavigate();
  const qc = useQueryClient();

  const [errorMsg, setErrorMsg] = useState('');
  const [complaintText, setComplaintText] = useState('');
  const [inspectionText, setInspectionText] = useState('');
  const [diagTitle, setDiagTitle] = useState('');
  const [diagDetails, setDiagDetails] = useState('');
  const [diagConfidence, setDiagConfidence] = useState('SUSPECTED');
  const [parentDiagId, setParentDiagId] = useState<string | null>(null);
  const [repairDesc, setRepairDesc] = useState('');
  const [qcNotes, setQcNotes] = useState('');
  const [selectedPartId, setSelectedPartId] = useState('');
  const [partQty, setPartQty] = useState('1');
  const [selectedServiceId, setSelectedServiceId] = useState('');
  const [labourDesc, setLabourDesc] = useState('');
  const [labourPrice, setLabourPrice] = useState('');
  const [nextStatus, setNextStatus] = useState('');
  const [statusRemarks, setStatusRemarks] = useState('');

  // Linking unregistered/snapshot records later
  const [linkCustOpen, setLinkCustOpen] = useState(false);
  const [linkCustTab, setLinkCustTab] = useState<'CREATE' | 'EXISTING'>('CREATE');
  const [linkExistingCust, setLinkExistingCust] = useState<{ id: string; fullName: string; primaryMobile: string } | null>(null);
  const [linkCustName, setLinkCustName] = useState('');
  const [linkCustMobile, setLinkCustMobile] = useState('');
  const [linkCustEmail, setLinkCustEmail] = useState('');
  const [linkCustCity, setLinkCustCity] = useState('');
  const [linkCustAddress, setLinkCustAddress] = useState('');

  const [linkVehOpen, setLinkVehOpen] = useState(false);
  const [linkVehTab, setLinkVehTab] = useState<'CREATE' | 'EXISTING'>('CREATE');
  const [linkExistingVeh, setLinkExistingVeh] = useState<{ id: string; registrationNumber: string; brandName: string; modelName: string } | null>(null);
  const [linkVehCatId, setLinkVehCatId] = useState('');
  const [linkVehBrandId, setLinkVehBrandId] = useState('');
  const [linkVehModelId, setLinkVehModelId] = useState('');
  const [linkVehRegNo, setLinkVehRegNo] = useState('');
  const [linkVehColour, setLinkVehColour] = useState('');

  const { data: detail, isLoading } = useQuery({
    queryKey: ['job-card', id],
    queryFn: async () => unwrap<JobCardDetail>(await apiClient.get(`/job-cards/${id}`)),
    enabled: Boolean(id),
  });

  const { data: custOptions } = useQuery({
    queryKey: ['link-cust-options'],
    queryFn: async () => unwrap<{ content: Array<{ id: string; fullName: string; primaryMobile: string }> }>(await apiClient.get('/customers?size=100')),
    enabled: linkCustOpen,
  });

  const { data: vehOptions } = useQuery({
    queryKey: ['link-veh-options'],
    queryFn: async () => unwrap<{ content: Array<{ id: string; registrationNumber: string; brandName: string; modelName: string }> }>(await apiClient.get('/vehicles/search?query=&size=100')),
    enabled: linkVehOpen,
  });

  const { data: vehCategories } = useQuery({
    queryKey: ['vc-categories'],
    queryFn: async () => unwrap<Array<{ id: string; name: string }>>(await apiClient.get('/vehicle-catalog/categories')),
    enabled: linkVehOpen,
  });

  const { data: vehBrands } = useQuery({
    queryKey: ['vc-brands'],
    queryFn: async () => unwrap<Array<{ id: string; name: string }>>(await apiClient.get('/vehicle-catalog/brands')),
    enabled: linkVehOpen,
  });

  const { data: vehModels } = useQuery({
    queryKey: ['vc-models', linkVehBrandId],
    queryFn: async () => unwrap<Array<{ id: string; name: string; categoryId: string }>>(await apiClient.get(`/vehicle-catalog/models?brandId=${linkVehBrandId}`)),
    enabled: linkVehOpen && Boolean(linkVehBrandId),
  });

  const { data: mechanics } = useQuery({
    queryKey: ['mech-list'],
    queryFn: async () => unwrap<Array<{ id: string; fullName: string }>>(await apiClient.get('/employees?role=MECHANIC')),
    enabled: hasPermission('JOBCARD_UPDATE'),
  });

  const { data: parts } = useQuery({
    queryKey: ['parts-dropdown'],
    queryFn: async () => unwrap<Array<{ id: string; partCode: string; name: string; sellingPrice: number }>>(await apiClient.get('/spare-parts')),
    enabled: hasPermission('REPAIR_WRITE') || hasPermission('INVENTORY_WRITE'),
  });

  const { data: services } = useQuery({
    queryKey: ['services-dropdown'],
    queryFn: async () => unwrap<Array<{ id: string; name: string; effectiveLabourPrice: number }>>(await apiClient.get('/services')),
    enabled: hasPermission('REPAIR_WRITE') || hasPermission('ESTIMATE_MANAGE') || hasPermission('JOBCARD_UPDATE'),
  });

  const invalidate = () => {
    qc.invalidateQueries({ queryKey: ['job-card', id] });
    qc.invalidateQueries({ queryKey: ['job-cards'] });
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

  if (isLoading || !detail) {
    return <Typography>{t('app.loading')}</Typography>;
  }

  const s = detail.summary;
  const availableNext = NEXT_STATUS_OPTIONS[s.status] || [];

  return (
    <Box>
      <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 2, flexWrap: 'wrap', gap: 1 }}>
        <Stack direction="row" spacing={1} alignItems="center">
          <Button startIcon={<ArrowBack />} onClick={() => navigate('/job-cards')}>{t('jobCard.title')}</Button>
          <Typography variant="h5">{s.jobCardNumber}</Typography>
          <Chip label={t(`jobCard.statuses.${s.status}`, s.status)} color="primary" />
          <Chip label={s.approvalStatus} size="small" color={s.approvalStatus === 'APPROVED' ? 'success' : 'warning'} variant="outlined" />
        </Stack>
        <Stack direction="row" spacing={1} flexWrap="wrap">
          <Button variant="outlined" size="small" startIcon={<Download />} onClick={() => downloadAuthorizedPdf(`/job-cards/${s.id}/pdf`, `${s.jobCardNumber}.pdf`)}>
            {t('app.downloadPdf')}
          </Button>
          <Button
            variant="outlined"
            size="small"
            color="success"
            startIcon={<Share />}
            onClick={() => openWhatsappShare(s.customerMobile, `Hello ${s.customerName}, status update for ${s.registrationNumber} (${s.jobCardNumber}): ${s.status}.`)}
          >
            {t('app.shareWhatsapp')}
          </Button>
          {hasPermission('INVOICE_ISSUE') && (
            <Button
              variant="contained"
              size="small"
              color="secondary"
              startIcon={<ReceiptLong />}
              onClick={() =>
                act.mutate(async () => {
                  const inv = unwrap<{ id: string }>(await apiClient.post('/invoices', { jobCardId: s.id }));
                  navigate(`/invoices?highlight=${inv.id}`);
                })
              }
            >
              {t('billing.generateInvoice')}
            </Button>
          )}
        </Stack>
      </Box>

      {errorMsg && <Alert severity="error" sx={{ mb: 2 }}>{errorMsg}</Alert>}

      <Grid container spacing={2}>
        {/* Overview & Status Control */}
        <Grid size={{ xs: 12, md: 4 }}>
          <Card sx={{ mb: 2 }}>
            <CardContent>
              <Typography variant="subtitle1" gutterBottom>{s.registrationNumber} — {s.vehicleName}</Typography>
              <Stack direction="row" spacing={0.75} sx={{ mb: 1, flexWrap: 'wrap', gap: 0.5 }}>
                {!s.customerRegistered && <Chip label={`${t('jobCard.customer')}: ${t('jobCard.jobCardOnlyBadge')}`} size="small" color="warning" variant="outlined" />}
                {s.customerRegistered && s.customerIncomplete && <Chip label={`${t('jobCard.customer')}: ${t('jobCard.incompleteProfile')}`} size="small" color="info" variant="outlined" />}
                {!s.vehicleRegistered && <Chip label={`${t('jobCard.vehicle')}: ${t('jobCard.notRegistered')}`} size="small" color="warning" variant="outlined" />}
                {s.vehicleRegistered && s.vehicleIncomplete && <Chip label={`${t('jobCard.vehicle')}: ${t('jobCard.incompleteProfile')}`} size="small" color="info" variant="outlined" />}
              </Stack>
              <Typography variant="body2">{s.customerName} ({s.customerMobile})</Typography>
              {detail.ownershipMismatchOverride && (
                <Alert severity="info" sx={{ mt: 1 }}>
                  {t('jobCard.overrideOwnershipMismatch')}: {detail.ownershipMismatchReason || '—'}
                </Alert>
              )}
              {(hasPermission('JOBCARD_UPDATE') && ((!s.customerRegistered && hasPermission('CUSTOMER_WRITE')) || (!s.vehicleRegistered && hasPermission('VEHICLE_WRITE')))) && (
                <Stack direction="row" spacing={1} sx={{ mt: 1.5, flexWrap: 'wrap', gap: 1 }}>
                  {!s.customerRegistered && hasPermission('CUSTOMER_WRITE') && (
                    <Button
                      size="small"
                      variant="outlined"
                      startIcon={<LinkIcon />}
                      onClick={() => {
                        setLinkCustTab('CREATE');
                        setLinkCustName(detail.customerSnapshot?.fullName || s.customerName);
                        setLinkCustMobile(detail.customerSnapshot?.primaryMobile || s.customerMobile);
                        setLinkCustEmail(detail.customerSnapshot?.email || '');
                        setLinkCustCity(detail.customerSnapshot?.city || '');
                        setLinkCustAddress(detail.customerSnapshot?.address || '');
                        setLinkCustOpen(true);
                      }}
                    >
                      {t('jobCard.registerLinkCustomer')}
                    </Button>
                  )}
                  {!s.vehicleRegistered && hasPermission('VEHICLE_WRITE') && (
                    <Button
                      size="small"
                      variant="outlined"
                      startIcon={<LinkIcon />}
                      onClick={() => {
                        setLinkVehTab('CREATE');
                        setLinkVehCatId(detail.vehicleSnapshot?.categoryId || '');
                        setLinkVehBrandId(detail.vehicleSnapshot?.brandId || '');
                        setLinkVehModelId(detail.vehicleSnapshot?.modelId || '');
                        setLinkVehRegNo(detail.vehicleSnapshot?.registrationNumber || '');
                        setLinkVehColour(detail.vehicleSnapshot?.colour || '');
                        setLinkVehOpen(true);
                      }}
                    >
                      {t('jobCard.registerLinkVehicle')}
                    </Button>
                  )}
                </Stack>
              )}
              {(detail.customerSnapshot || detail.vehicleSnapshot) && (
                <Box sx={{ mt: 1.5, p: 1, borderRadius: 1, bgcolor: 'background.default', border: '1px solid', borderColor: 'divider' }}>
                  <Typography variant="caption" fontWeight={700} color="text.secondary" display="block">
                    {t('jobCard.originalSnapshot')}
                  </Typography>
                  {detail.customerSnapshot && (
                    <Typography variant="caption" color="text.secondary" display="block">
                      {detail.customerSnapshot.fullName} • {detail.customerSnapshot.primaryMobile}
                    </Typography>
                  )}
                  {detail.vehicleSnapshot && (
                    <Typography variant="caption" color="text.secondary" display="block">
                      {detail.vehicleSnapshot.brandName || ''} {detail.vehicleSnapshot.modelName || ''} • {detail.vehicleSnapshot.registrationNumber || t('jobCard.notRegistered')}
                    </Typography>
                  )}
                </Box>
              )}
              <Typography variant="body2" color="text.secondary">
                {t('jobCard.odometer')}: {s.odometerReading} km • {t('jobCard.fuelLevel')}: {detail.fuelLevel || '—'}
              </Typography>
              <Typography variant="body2" color="text.secondary">
                {t('jobCard.assignedMechanic')}: {s.assignedMechanicName || 'Unassigned'}
              </Typography>
              {s.estimateAmount !== null && (
                <Typography variant="h6" color="primary.main" sx={{ mt: 1 }}>
                  {t('jobCard.estimateAmount')}: {formatCurrency(s.estimateAmount)}
                </Typography>
              )}

              {hasPermission('JOBCARD_UPDATE') && mechanics && (
                <TextField
                  select
                  fullWidth
                  size="small"
                  label={t('jobCard.assignedMechanic')}
                  value={s.assignedMechanicId || ''}
                  onChange={(e) => act.mutate(() => apiClient.patch(`/job-cards/${s.id}/assign-mechanic`, { mechanicId: e.target.value }))}
                  sx={{ mt: 2 }}
                >
                  {mechanics.map((m) => <MenuItem key={m.id} value={m.id}>{m.fullName}</MenuItem>)}
                </TextField>
              )}

              {hasPermission('JOBCARD_UPDATE') && availableNext.length > 0 && (
                <Box sx={{ mt: 2, pt: 2, borderTop: '1px solid #E2E8F0' }}>
                  <Typography variant="subtitle2" gutterBottom>{t('jobCard.transitionStatus')}</Typography>
                  <Stack spacing={1}>
                    <TextField select size="small" label={t('app.status')} value={nextStatus} onChange={(e) => setNextStatus(e.target.value)}>
                      {availableNext.map((st) => <MenuItem key={st} value={st}>{t(`jobCard.statuses.${st}`, st)}</MenuItem>)}
                    </TextField>
                    <TextField size="small" placeholder="Remarks" value={statusRemarks} onChange={(e) => setStatusRemarks(e.target.value)} />
                    <Button
                      variant="contained"
                      size="small"
                      disabled={!nextStatus}
                      onClick={() => act.mutate(async () => {
                        await apiClient.patch(`/job-cards/${s.id}/status`, { status: nextStatus, remarks: statusRemarks });
                        setNextStatus('');
                        setStatusRemarks('');
                      })}
                    >
                      {t('app.confirm')}
                    </Button>
                  </Stack>
                </Box>
              )}

              {hasPermission('ESTIMATE_MANAGE') && s.approvalStatus !== 'APPROVED' && (
                <Stack direction="row" spacing={1} sx={{ mt: 2 }}>
                  <Button
                    variant="contained"
                    color="success"
                    size="small"
                    fullWidth
                    onClick={() => act.mutate(() => apiClient.post(`/job-cards/${s.id}/approval`, { approved: true, approvedByName: s.customerName }))}
                  >
                    {t('jobCard.approveCustomer')}
                  </Button>
                  <Button
                    variant="outlined"
                    size="small"
                    fullWidth
                    onClick={() => act.mutate(() => apiClient.post('/estimates', { jobCardId: s.id }))}
                  >
                    {t('billing.newEstimate')}
                  </Button>
                </Stack>
              )}
            </CardContent>
          </Card>

          {/* Photos & Timeline */}
          <Card sx={{ mb: 2 }}>
            <CardContent>
              <Typography variant="subtitle1" gutterBottom>{t('jobCard.photos')}</Typography>
              <Button variant="outlined" component="label" size="small" startIcon={<CameraAlt />} sx={{ mb: 1.5 }}>
                {t('jobCard.uploadPhoto')}
                <input type="file" hidden accept="image/*,.pdf" capture="environment" onChange={handlePhotoUpload} />
              </Button>
              <Stack spacing={0.75}>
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
            </CardContent>
          </Card>

          <Card>
            <CardContent>
              <Typography variant="subtitle1" gutterBottom>{t('jobCard.timeline')}</Typography>
              <Stack spacing={1}>
                {detail.timeline.map((tl) => (
                  <Box key={tl.id} sx={{ borderLeft: '3px solid #0F2942', pl: 1.25 }}>
                    <Typography variant="caption" fontWeight={700}>{tl.toStatus}</Typography>
                    <Typography variant="caption" color="text.secondary" display="block">
                      {tl.changedByName} • {formatDateTime(tl.changedAt)}
                    </Typography>
                    {tl.remarks && <Typography variant="caption">{tl.remarks}</Typography>}
                  </Box>
                ))}
              </Stack>
            </CardContent>
          </Card>
        </Grid>

        {/* Complaints, Inspection, Versioned Diagnosis, Repairs, Parts & Labour */}
        <Grid size={{ xs: 12, md: 8 }}>
          <Stack spacing={2}>
            {/* Complaints */}
            <Card>
              <CardContent>
                <Typography variant="subtitle1" gutterBottom>{t('vehicle.complaints')}</Typography>
                {detail.complaints.map((c) => (
                  <Chip key={c.id} label={`[${c.severity}] ${c.complaintText}`} sx={{ mr: 1, mb: 1 }} />
                ))}
                {(hasPermission('JOBCARD_CREATE') || hasPermission('JOBCARD_UPDATE')) && (
                  <Stack direction="row" spacing={1} sx={{ mt: 1 }}>
                    <TextField size="small" fullWidth placeholder={t('jobCard.addComplaint')} value={complaintText} onChange={(e) => setComplaintText(e.target.value)} />
                    <Button variant="outlined" disabled={!complaintText.trim()} onClick={() => act.mutate(async () => {
                      await apiClient.post(`/job-cards/${s.id}/complaints`, { complaintText, severity: 'MEDIUM' });
                      setComplaintText('');
                    })}>{t('app.create')}</Button>
                  </Stack>
                )}
              </CardContent>
            </Card>

            {/* Inspection & Versioned Diagnosis */}
            <Card>
              <CardContent>
                <Typography variant="subtitle1" gutterBottom>{t('vehicle.diagnoses')}</Typography>
                {detail.inspections.map((ins) => (
                  <Alert key={ins.id} severity="info" sx={{ mb: 1 }}>
                    <strong>Inspection ({ins.inspectorName}):</strong> {ins.findings}
                  </Alert>
                ))}
                {hasPermission('DIAGNOSIS_WRITE') && (
                  <Stack direction="row" spacing={1} sx={{ mb: 2 }}>
                    <TextField size="small" fullWidth placeholder={t('jobCard.addInspection')} value={inspectionText} onChange={(e) => setInspectionText(e.target.value)} />
                    <Button variant="outlined" disabled={!inspectionText.trim()} onClick={() => act.mutate(async () => {
                      await apiClient.post(`/job-cards/${s.id}/inspections`, { findings: inspectionText });
                      setInspectionText('');
                    })}>{t('app.save')}</Button>
                  </Stack>
                )}

                <Divider sx={{ my: 1.5 }} />
                <Stack spacing={1} sx={{ mb: 2 }}>
                  {detail.diagnoses.map((d) => (
                    <Box key={d.id} sx={{ p: 1.25, border: '1px solid #E2E8F0', borderRadius: 1.5, display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 1 }}>
                      <Box>
                        <Typography variant="subtitle2">
                          v{d.versionNumber} — {d.title}
                        </Typography>
                        <Typography variant="body2">{d.details}</Typography>
                        <Typography variant="caption" color="text.secondary">{d.diagnosedByName} • {formatDateTime(d.diagnosedAt)}</Typography>
                      </Box>
                      <Stack alignItems="flex-end" spacing={0.5}>
                        <Chip
                          label={t(`jobCard.confidenceStatuses.${d.confidenceStatus}`, d.confidenceStatus)}
                          size="small"
                          color={d.confidenceStatus === 'CONFIRMED' ? 'success' : d.confidenceStatus === 'SUSPECTED' ? 'warning' : 'error'}
                        />
                        {hasPermission('DIAGNOSIS_WRITE') && (
                          <Button size="small" onClick={() => { setParentDiagId(d.id); setDiagTitle(d.title); setDiagDetails(d.details); setDiagConfidence('CONFIRMED'); }}>
                            New Version
                          </Button>
                        )}
                      </Stack>
                    </Box>
                  ))}
                </Stack>

                {hasPermission('DIAGNOSIS_WRITE') && (
                  <Grid container spacing={1}>
                    <Grid size={{ xs: 12, sm: 5 }}>
                      <TextField size="small" fullWidth placeholder="Diagnosis title" value={diagTitle} onChange={(e) => setDiagTitle(e.target.value)} />
                    </Grid>
                    <Grid size={{ xs: 12, sm: 4 }}>
                      <TextField select size="small" fullWidth label={t('jobCard.confidence')} value={diagConfidence} onChange={(e) => setDiagConfidence(e.target.value)}>
                        <MenuItem value="SUSPECTED">{t('jobCard.confidenceStatuses.SUSPECTED')}</MenuItem>
                        <MenuItem value="CONFIRMED">{t('jobCard.confidenceStatuses.CONFIRMED')}</MenuItem>
                        <MenuItem value="UNRESOLVED">{t('jobCard.confidenceStatuses.UNRESOLVED')}</MenuItem>
                      </TextField>
                    </Grid>
                    <Grid size={{ xs: 12, sm: 3 }}>
                      <Button fullWidth variant="contained" disabled={!diagTitle.trim() || !diagDetails.trim()} onClick={() => act.mutate(async () => {
                        await apiClient.post(`/job-cards/${s.id}/diagnoses`, { title: diagTitle, details: diagDetails, confidenceStatus: diagConfidence, parentDiagnosisId: parentDiagId });
                        setDiagTitle('');
                        setDiagDetails('');
                        setParentDiagId(null);
                      })}>{t('jobCard.addDiagnosis')}</Button>
                    </Grid>
                    <Grid size={{ xs: 12 }}>
                      <TextField size="small" fullWidth placeholder="Diagnosis findings & root cause details" value={diagDetails} onChange={(e) => setDiagDetails(e.target.value)} />
                    </Grid>
                  </Grid>
                )}
              </CardContent>
            </Card>

            {/* Repairs */}
            <Card>
              <CardContent>
                <Typography variant="subtitle1" gutterBottom>{t('vehicle.repairs')}</Typography>
                <Stack spacing={1} sx={{ mb: 1.5 }}>
                  {detail.repairs.map((r) => (
                    <Box key={r.id} sx={{ p: 1.25, border: '1px solid #E2E8F0', borderRadius: 1.5 }}>
                      <Typography variant="body2" fontWeight={600}>{r.description}</Typography>
                      {r.qualityCheckNotes && <Typography variant="caption" color="success.main">QC: {r.qualityCheckNotes}</Typography>}
                    </Box>
                  ))}
                </Stack>
                {hasPermission('REPAIR_WRITE') && (
                  <Grid container spacing={1}>
                    <Grid size={{ xs: 12, sm: 6 }}>
                      <TextField size="small" fullWidth placeholder="Work performed" value={repairDesc} onChange={(e) => setRepairDesc(e.target.value)} />
                    </Grid>
                    <Grid size={{ xs: 12, sm: 4 }}>
                      <TextField size="small" fullWidth placeholder="Quality check notes" value={qcNotes} onChange={(e) => setQcNotes(e.target.value)} />
                    </Grid>
                    <Grid size={{ xs: 12, sm: 2 }}>
                      <Button fullWidth variant="contained" disabled={!repairDesc.trim()} onClick={() => act.mutate(async () => {
                        await apiClient.post(`/job-cards/${s.id}/repairs`, { description: repairDesc, qualityCheckNotes: qcNotes, markCompleted: true });
                        setRepairDesc('');
                        setQcNotes('');
                      })}>{t('app.save')}</Button>
                    </Grid>
                  </Grid>
                )}
              </CardContent>
            </Card>

            {/* Parts & Labour */}
            <Card>
              <CardContent>
                <Typography variant="subtitle1" gutterBottom>{t('vehicle.partsReplaced')} &amp; Labour</Typography>
                {detail.parts.map((p) => (
                  <Typography key={p.id} variant="body2">
                    • [PART] {p.partName} × {p.quantity} {p.totalAmount !== null ? `= ${formatCurrency(p.totalAmount)}` : ''}
                  </Typography>
                ))}
                {detail.labour.map((l) => (
                  <Typography key={l.id} variant="body2">
                    • [LABOUR] {l.description} × {l.hours}h {l.totalAmount !== null ? `= ${formatCurrency(l.totalAmount)}` : ''}
                  </Typography>
                ))}

                {(hasPermission('REPAIR_WRITE') || hasPermission('INVENTORY_WRITE')) && parts && (
                  <Grid container spacing={1} sx={{ mt: 1.5 }}>
                    <Grid size={{ xs: 12, sm: 6 }}>
                      <TextField select size="small" fullWidth label={t('jobCard.issuePart')} value={selectedPartId} onChange={(e) => setSelectedPartId(e.target.value)}>
                        {parts.map((p) => <MenuItem key={p.id} value={p.id}>{p.partCode} — {p.name}</MenuItem>)}
                      </TextField>
                    </Grid>
                    <Grid size={{ xs: 6, sm: 3 }}>
                      <TextField size="small" type="number" fullWidth label="Qty" value={partQty} onChange={(e) => setPartQty(e.target.value)} />
                    </Grid>
                    <Grid size={{ xs: 6, sm: 3 }}>
                      <Button fullWidth variant="outlined" disabled={!selectedPartId} onClick={() => act.mutate(async () => {
                        await apiClient.post(`/job-cards/${s.id}/parts`, { sparePartId: selectedPartId, quantity: parseFloat(partQty || '1') });
                        setSelectedPartId('');
                      })}>Issue Part</Button>
                    </Grid>
                  </Grid>
                )}

                {(hasPermission('REPAIR_WRITE') || hasPermission('ESTIMATE_MANAGE') || hasPermission('JOBCARD_UPDATE')) && services && (
                  <Grid container spacing={1} sx={{ mt: 1 }}>
                    <Grid size={{ xs: 12, sm: 5 }}>
                      <TextField select size="small" fullWidth label={t('jobCard.addLabour')} value={selectedServiceId} onChange={(e) => {
                        setSelectedServiceId(e.target.value);
                        const svc = services.find((x) => x.id === e.target.value);
                        if (svc) {
                          setLabourDesc(svc.name);
                          setLabourPrice(String(svc.effectiveLabourPrice));
                        }
                      }}>
                        {services.map((svc) => <MenuItem key={svc.id} value={svc.id}>{svc.name}</MenuItem>)}
                      </TextField>
                    </Grid>
                    <Grid size={{ xs: 6, sm: 4 }}>
                      <TextField size="small" fullWidth label="Description" value={labourDesc} onChange={(e) => setLabourDesc(e.target.value)} />
                    </Grid>
                    <Grid size={{ xs: 6, sm: 3 }}>
                      <Button fullWidth variant="outlined" disabled={!selectedServiceId && (!labourDesc || !labourPrice)} onClick={() => act.mutate(async () => {
                        await apiClient.post(`/job-cards/${s.id}/labour`, {
                          serviceId: selectedServiceId || null,
                          description: labourDesc,
                          hours: 1,
                          unitPrice: labourPrice ? parseFloat(labourPrice) : null,
                        });
                        setSelectedServiceId('');
                        setLabourDesc('');
                        setLabourPrice('');
                      })}>Add Labour</Button>
                    </Grid>
                  </Grid>
                )}
              </CardContent>
            </Card>
          </Stack>
        </Grid>
      </Grid>

      {/* Register / Link Customer Dialog */}
      <Dialog open={linkCustOpen} onClose={() => setLinkCustOpen(false)} maxWidth="sm" fullWidth>
        <DialogTitle>{t('jobCard.registerLinkCustomer')}</DialogTitle>
        <DialogContent dividers>
          <Stack spacing={2}>
            <ToggleButtonGroup size="small" exclusive value={linkCustTab} onChange={(_, v) => v && setLinkCustTab(v)}>
              <ToggleButton value="CREATE">{t('jobCard.createAndLinkRecord')}</ToggleButton>
              <ToggleButton value="EXISTING">{t('jobCard.linkExistingRecord')}</ToggleButton>
            </ToggleButtonGroup>
            {linkCustTab === 'EXISTING' ? (
              <Autocomplete
                options={custOptions?.content || []}
                value={linkExistingCust}
                onChange={(_, v) => setLinkExistingCust(v)}
                getOptionLabel={(o) => `${o.fullName} (${o.primaryMobile})`}
                renderInput={(params) => <TextField {...params} size="small" label={t('jobCard.selectExistingCustomer')} />}
              />
            ) : (
              <Stack spacing={1.5}>
                <TextField label={`${t('customer.fullName')} *`} size="small" value={linkCustName} onChange={(e) => setLinkCustName(e.target.value)} />
                <TextField label={`${t('customer.primaryMobile')} *`} size="small" value={linkCustMobile} onChange={(e) => setLinkCustMobile(e.target.value)} />
                <TextField label={t('customer.email')} size="small" value={linkCustEmail} onChange={(e) => setLinkCustEmail(e.target.value)} />
                <TextField label={t('customer.city')} size="small" value={linkCustCity} onChange={(e) => setLinkCustCity(e.target.value)} />
                <TextField label={t('customer.address')} size="small" value={linkCustAddress} onChange={(e) => setLinkCustAddress(e.target.value)} />
              </Stack>
            )}
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setLinkCustOpen(false)}>{t('app.cancel')}</Button>
          <Button
            variant="contained"
            disabled={linkCustTab === 'EXISTING' ? !linkExistingCust : !linkCustName.trim() || !linkCustMobile.trim()}
            onClick={() => act.mutate(async () => {
              await apiClient.post(`/job-cards/${s.id}/link-customer`, linkCustTab === 'EXISTING'
                ? { existingCustomerId: linkExistingCust?.id }
                : { fullName: linkCustName, primaryMobile: linkCustMobile, email: linkCustEmail || null, city: linkCustCity || null, address: linkCustAddress || null });
              setLinkCustOpen(false);
            })}
          >
            {t('app.confirm')}
          </Button>
        </DialogActions>
      </Dialog>

      {/* Register / Link Vehicle Dialog */}
      <Dialog open={linkVehOpen} onClose={() => setLinkVehOpen(false)} maxWidth="sm" fullWidth>
        <DialogTitle>{t('jobCard.registerLinkVehicle')}</DialogTitle>
        <DialogContent dividers>
          <Stack spacing={2}>
            <ToggleButtonGroup size="small" exclusive value={linkVehTab} onChange={(_, v) => v && setLinkVehTab(v)}>
              <ToggleButton value="CREATE">{t('jobCard.createAndLinkRecord')}</ToggleButton>
              <ToggleButton value="EXISTING">{t('jobCard.linkExistingRecord')}</ToggleButton>
            </ToggleButtonGroup>
            {linkVehTab === 'EXISTING' ? (
              <Autocomplete
                options={vehOptions?.content || []}
                value={linkExistingVeh}
                onChange={(_, v) => setLinkExistingVeh(v)}
                getOptionLabel={(v) => `${v.registrationNumber} — ${v.brandName} ${v.modelName}`}
                renderInput={(params) => <TextField {...params} size="small" label={t('jobCard.selectExistingVehicle')} />}
              />
            ) : (
              <Stack spacing={1.5}>
                <TextField select label={`${t('vehicle.category')} *`} size="small" value={linkVehCatId} onChange={(e) => setLinkVehCatId(e.target.value)}>
                  {vehCategories?.map((c) => <MenuItem key={c.id} value={c.id}>{c.name}</MenuItem>)}
                </TextField>
                <TextField select label={`${t('vehicle.brand')} *`} size="small" value={linkVehBrandId} onChange={(e) => { setLinkVehBrandId(e.target.value); setLinkVehModelId(''); }}>
                  {vehBrands?.map((b) => <MenuItem key={b.id} value={b.id}>{b.name}</MenuItem>)}
                </TextField>
                <TextField select label={`${t('vehicle.model')} (${t('jobCard.optional')})`} size="small" value={linkVehModelId} onChange={(e) => setLinkVehModelId(e.target.value)}>
                  <MenuItem value="">—</MenuItem>
                  {vehModels?.filter((m) => !linkVehCatId || m.categoryId === linkVehCatId).map((m) => <MenuItem key={m.id} value={m.id}>{m.name}</MenuItem>)}
                </TextField>
                <TextField label={`${t('vehicle.registrationNumber')} (${t('jobCard.optional')})`} size="small" value={linkVehRegNo} onChange={(e) => setLinkVehRegNo(e.target.value.toUpperCase())} />
                <TextField label={t('vehicle.colour')} size="small" value={linkVehColour} onChange={(e) => setLinkVehColour(e.target.value)} />
              </Stack>
            )}
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setLinkVehOpen(false)}>{t('app.cancel')}</Button>
          <Button
            variant="contained"
            disabled={linkVehTab === 'EXISTING' ? !linkExistingVeh : !linkVehCatId || !linkVehBrandId}
            onClick={() => act.mutate(async () => {
              await apiClient.post(`/job-cards/${s.id}/link-vehicle`, linkVehTab === 'EXISTING'
                ? { existingVehicleId: linkExistingVeh?.id }
                : { categoryId: linkVehCatId, brandId: linkVehBrandId, modelId: linkVehModelId || null, registrationNumber: linkVehRegNo || null, colour: linkVehColour || null });
              setLinkVehOpen(false);
            })}
          >
            {t('app.confirm')}
          </Button>
        </DialogActions>
      </Dialog>
    </Box>
  );
};
