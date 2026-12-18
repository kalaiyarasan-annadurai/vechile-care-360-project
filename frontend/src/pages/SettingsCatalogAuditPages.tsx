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
  Tab,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  Tabs,
  TextField,
  Typography,
} from '@mui/material';
import { Add } from '@mui/icons-material';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { apiClient, extractErrorMessage, unwrap } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { formatCurrency, formatDateTime } from '../utils/format';

export const CatalogPage: React.FC = () => {
  const { t } = useTranslation();
  const qc = useQueryClient();
  const [tab, setTab] = useState(0);
  const [brandName, setBrandName] = useState('');
  const [svcCode, setSvcCode] = useState('');
  const [svcName, setSvcName] = useState('');
  const [svcPrice, setSvcPrice] = useState('');
  const [svcCatId, setSvcCatId] = useState('');

  const { data: services } = useQuery({
    queryKey: ['cat-services'],
    queryFn: async () => unwrap<Array<{ id: string; serviceCode: string; name: string; categoryName: string; effectiveLabourPrice: number; taxRate: number }>>(await apiClient.get('/services')),
  });
  const { data: serviceCats } = useQuery({
    queryKey: ['cat-scats'],
    queryFn: async () => unwrap<Array<{ id: string; name: string }>>(await apiClient.get('/service-categories')),
  });
  const { data: taxes } = useQuery({
    queryKey: ['cat-taxes'],
    queryFn: async () => unwrap<Array<{ id: string; code: string; name: string; totalRate: number; cgstRate: number; sgstRate: number; igstRate: number; sacHsnCode: string }>>(await apiClient.get('/taxes')),
  });
  const { data: brands } = useQuery({
    queryKey: ['cat-brands'],
    queryFn: async () => unwrap<Array<{ id: string; name: string }>>(await apiClient.get('/vehicle-catalog/brands')),
  });
  const { data: washServices } = useQuery({
    queryKey: ['cat-wash'],
    queryFn: async () => unwrap<Array<{ id: string; code: string; name: string; basePrice: number; estimatedMinutes: number }>>(await apiClient.get('/wash-services')),
  });

  const addBrand = useMutation({
    mutationFn: async () => apiClient.post('/vehicle-catalog/brands', { name: brandName }),
    onSuccess: () => { qc.invalidateQueries({ queryKey: ['cat-brands'] }); setBrandName(''); },
  });

  const addService = useMutation({
    mutationFn: async () => apiClient.post('/services', { categoryId: svcCatId, serviceCode: svcCode, name: svcName, labourPrice: parseFloat(svcPrice || '0') }),
    onSuccess: () => { qc.invalidateQueries({ queryKey: ['cat-services'] }); setSvcCode(''); setSvcName(''); setSvcPrice(''); },
  });

  return (
    <Box>
      <Typography variant="h5" sx={{ mb: 2 }}>{t('nav.catalog')}</Typography>
      <Tabs value={tab} onChange={(_, v) => setTab(v)} sx={{ mb: 2 }}>
        <Tab label="Services" />
        <Tab label="Wash Packages" />
        <Tab label="Vehicle Brands" />
        <Tab label="GST & Tax Slabs" />
      </Tabs>

      {tab === 0 && (
        <Stack spacing={2}>
          <Card>
            <CardContent>
              <Grid container spacing={1}>
                <Grid size={{ xs: 12, sm: 3 }}>
                  <TextField select size="small" fullWidth label="Category" value={svcCatId} onChange={(e) => setSvcCatId(e.target.value)}>
                    {(serviceCats || []).map((c) => <MenuItem key={c.id} value={c.id}>{c.name}</MenuItem>)}
                  </TextField>
                </Grid>
                <Grid size={{ xs: 6, sm: 2 }}><TextField size="small" fullWidth label="Code" value={svcCode} onChange={(e) => setSvcCode(e.target.value)} /></Grid>
                <Grid size={{ xs: 6, sm: 4 }}><TextField size="small" fullWidth label="Service Name" value={svcName} onChange={(e) => setSvcName(e.target.value)} /></Grid>
                <Grid size={{ xs: 6, sm: 2 }}><TextField size="small" fullWidth type="number" label="Labour Price" value={svcPrice} onChange={(e) => setSvcPrice(e.target.value)} /></Grid>
                <Grid size={{ xs: 6, sm: 1 }}><Button fullWidth variant="contained" disabled={!svcCatId || !svcCode || !svcName} onClick={() => addService.mutate()}>Add</Button></Grid>
              </Grid>
            </CardContent>
          </Card>
          <Card>
            <Table size="small">
              <TableHead><TableRow><TableCell>Code</TableCell><TableCell>Name</TableCell><TableCell>Category</TableCell><TableCell>Labour</TableCell><TableCell>GST %</TableCell></TableRow></TableHead>
              <TableBody>
                {(services || []).map((s) => (
                  <TableRow key={s.id}><TableCell>{s.serviceCode}</TableCell><TableCell>{s.name}</TableCell><TableCell>{s.categoryName}</TableCell><TableCell>{formatCurrency(s.effectiveLabourPrice)}</TableCell><TableCell>{s.taxRate}%</TableCell></TableRow>
                ))}
              </TableBody>
            </Table>
          </Card>
        </Stack>
      )}

      {tab === 1 && (
        <Card>
          <Table size="small">
            <TableHead><TableRow><TableCell>Code</TableCell><TableCell>Name</TableCell><TableCell>Price</TableCell><TableCell>Duration</TableCell></TableRow></TableHead>
            <TableBody>
              {(washServices || []).map((w) => (
                <TableRow key={w.id}><TableCell>{w.code}</TableCell><TableCell>{w.name}</TableCell><TableCell>{formatCurrency(w.basePrice)}</TableCell><TableCell>{w.estimatedMinutes} min</TableCell></TableRow>
              ))}
            </TableBody>
          </Table>
        </Card>
      )}

      {tab === 2 && (
        <Card>
          <CardContent>
            <Stack direction="row" spacing={1} sx={{ mb: 2 }}>
              <TextField size="small" label="Add Brand / Manufacturer" value={brandName} onChange={(e) => setBrandName(e.target.value)} />
              <Button variant="contained" disabled={!brandName.trim()} onClick={() => addBrand.mutate()}>Add</Button>
            </Stack>
            <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1 }}>
              {(brands || []).map((b) => <Chip key={b.id} label={b.name} />)}
            </Box>
          </CardContent>
        </Card>
      )}

      {tab === 3 && (
        <Card>
          <Table size="small">
            <TableHead><TableRow><TableCell>Code</TableCell><TableCell>Name</TableCell><TableCell>Total%</TableCell><TableCell>CGST%</TableCell><TableCell>SGST%</TableCell><TableCell>IGST%</TableCell><TableCell>HSN/SAC</TableCell></TableRow></TableHead>
            <TableBody>
              {(taxes || []).map((tx) => (
                <TableRow key={tx.id}><TableCell>{tx.code}</TableCell><TableCell>{tx.name}</TableCell><TableCell>{tx.totalRate}%</TableCell><TableCell>{tx.cgstRate}%</TableCell><TableCell>{tx.sgstRate}%</TableCell><TableCell>{tx.igstRate}%</TableCell><TableCell>{tx.sacHsnCode || '—'}</TableCell></TableRow>
              ))}
            </TableBody>
          </Table>
        </Card>
      )}
    </Box>
  );
};

export const SettingsPage: React.FC = () => {
  const { t } = useTranslation();
  const { hasPermission, refreshProfile } = useAuth();
  const qc = useQueryClient();

  const [branchOpen, setBranchOpen] = useState(false);
  const [empOpen, setEmpOpen] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');

  const [bCode, setBCode] = useState('');
  const [bName, setBName] = useState('');
  const [bCity, setBCity] = useState('');

  const [eName, setEName] = useState('');
  const [eEmail, setEEmail] = useState('');
  const [eMobile, setEMobile] = useState('');
  const [ePassword, setEPassword] = useState('');
  const [eRole, setERole] = useState('MECHANIC');

  const { data: branches } = useQuery({
    queryKey: ['settings-branches'],
    queryFn: async () => unwrap<Array<{ id: string; code: string; name: string; city: string; state: string; primary: boolean }>>(await apiClient.get('/branches')),
  });

  const { data: employees } = useQuery({
    queryKey: ['settings-employees'],
    queryFn: async () => unwrap<Array<{ id: string; fullName: string; email: string; mobile: string; roles: string[]; active: boolean }>>(await apiClient.get('/employees')),
    enabled: hasPermission('EMPLOYEE_MANAGE'),
  });

  const createBranch = useMutation({
    mutationFn: async () => apiClient.post('/branches', { code: bCode, name: bName, city: bCity, state: 'Tamil Nadu', stateCode: '33' }),
    onSuccess: async () => {
      qc.invalidateQueries({ queryKey: ['settings-branches'] });
      await refreshProfile();
      setBranchOpen(false);
      setBCode('');
      setBName('');
      setErrorMsg('');
    },
    onError: (err) => setErrorMsg(extractErrorMessage(err)),
  });

  const createEmployee = useMutation({
    mutationFn: async () => apiClient.post('/employees', { fullName: eName, email: eEmail, mobile: eMobile, password: ePassword, roleCodes: [eRole] }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['settings-employees'] });
      setEmpOpen(false);
      setEName('');
      setEEmail('');
      setEPassword('');
      setErrorMsg('');
    },
    onError: (err) => setErrorMsg(extractErrorMessage(err)),
  });

  return (
    <Box>
      <Typography variant="h5" sx={{ mb: 2 }}>{t('nav.settings')}</Typography>
      {errorMsg && <Alert severity="error" sx={{ mb: 2 }}>{errorMsg}</Alert>}

      <Grid container spacing={2.5}>
        <Grid size={{ xs: 12, md: 5 }}>
          <Card>
            <CardContent>
              <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 1.5 }}>
                <Typography variant="h6">Branches</Typography>
                {hasPermission('BRANCH_MANAGE') && (
                  <Button size="small" variant="contained" startIcon={<Add />} onClick={() => setBranchOpen(true)}>Add Branch</Button>
                )}
              </Box>
              <Stack spacing={1}>
                {(branches || []).map((b) => (
                  <Box key={b.id} sx={{ p: 1.25, border: '1px solid #E2E8F0', borderRadius: 1.5, display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                    <Box>
                      <Typography variant="subtitle2">{b.name} ({b.code})</Typography>
                      <Typography variant="caption" color="text.secondary">{b.city || b.state}</Typography>
                    </Box>
                    {b.primary && <Chip label="Primary" size="small" color="primary" />}
                  </Box>
                ))}
              </Stack>
            </CardContent>
          </Card>
        </Grid>

        {hasPermission('EMPLOYEE_MANAGE') && (
          <Grid size={{ xs: 12, md: 7 }}>
            <Card>
              <CardContent>
                <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 1.5 }}>
                  <Typography variant="h6">Employees &amp; Roles</Typography>
                  <Button size="small" variant="contained" startIcon={<Add />} onClick={() => setEmpOpen(true)}>Add Employee</Button>
                </Box>
                <Table size="small">
                  <TableHead><TableRow><TableCell>Name</TableCell><TableCell>Email</TableCell><TableCell>Roles</TableCell></TableRow></TableHead>
                  <TableBody>
                    {(employees || []).map((emp) => (
                      <TableRow key={emp.id}>
                        <TableCell>{emp.fullName}</TableCell>
                        <TableCell>{emp.email}</TableCell>
                        <TableCell>{emp.roles.map((r) => <Chip key={r} label={r} size="small" sx={{ mr: 0.5 }} />)}</TableCell>
                      </TableRow>
                    ))}
                  </TableBody>
                </Table>
              </CardContent>
            </Card>
          </Grid>
        )}
      </Grid>

      <Dialog open={branchOpen} onClose={() => setBranchOpen(false)} maxWidth="xs" fullWidth>
        <DialogTitle>Add Branch</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ mt: 1 }}>
            <TextField label="Branch Code" size="small" value={bCode} onChange={(e) => setBCode(e.target.value)} />
            <TextField label="Branch Name" size="small" value={bName} onChange={(e) => setBName(e.target.value)} />
            <TextField label="City" size="small" value={bCity} onChange={(e) => setBCity(e.target.value)} />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setBranchOpen(false)}>{t('app.cancel')}</Button>
          <Button variant="contained" disabled={!bCode || !bName} onClick={() => createBranch.mutate()}>{t('app.save')}</Button>
        </DialogActions>
      </Dialog>

      <Dialog open={empOpen} onClose={() => setEmpOpen(false)} maxWidth="xs" fullWidth>
        <DialogTitle>Add Employee</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ mt: 1 }}>
            <TextField label="Full Name" size="small" value={eName} onChange={(e) => setEName(e.target.value)} />
            <TextField label="Email" type="email" size="small" value={eEmail} onChange={(e) => setEEmail(e.target.value)} />
            <TextField label="Mobile" size="small" value={eMobile} onChange={(e) => setEMobile(e.target.value)} />
            <TextField label="Password" type="password" size="small" value={ePassword} onChange={(e) => setEPassword(e.target.value)} />
            <TextField select label="Role" size="small" value={eRole} onChange={(e) => setERole(e.target.value)}>
              {['MANAGER', 'RECEPTIONIST', 'MECHANIC', 'CASHIER', 'WASHER'].map((r) => <MenuItem key={r} value={r}>{r}</MenuItem>)}
            </TextField>
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setEmpOpen(false)}>{t('app.cancel')}</Button>
          <Button variant="contained" disabled={!eName || !eEmail || !ePassword} onClick={() => createEmployee.mutate()}>{t('app.save')}</Button>
        </DialogActions>
      </Dialog>
    </Box>
  );
};

export const AuditLogsPage: React.FC = () => {
  const { t } = useTranslation();
  const { data } = useQuery({
    queryKey: ['audit-logs'],
    queryFn: async () => unwrap<{ content: Array<{ id: string; actorEmail: string; action: string; entityType: string; summary: string; createdAt: string }> }>(await apiClient.get('/audit-logs?size=50')),
  });

  return (
    <Box>
      <Typography variant="h5" sx={{ mb: 2 }}>{t('nav.audit')}</Typography>
      <Card>
        <Table size="small">
          <TableHead><TableRow><TableCell>Time</TableCell><TableCell>Actor</TableCell><TableCell>Action</TableCell><TableCell>Entity</TableCell><TableCell>Summary</TableCell></TableRow></TableHead>
          <TableBody>
            {(data?.content || []).map((log) => (
              <TableRow key={log.id}>
                <TableCell>{formatDateTime(log.createdAt)}</TableCell>
                <TableCell>{log.actorEmail || 'System'}</TableCell>
                <TableCell><Chip label={log.action} size="small" /></TableCell>
                <TableCell>{log.entityType}</TableCell>
                <TableCell>{log.summary}</TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </Card>
    </Box>
  );
};
