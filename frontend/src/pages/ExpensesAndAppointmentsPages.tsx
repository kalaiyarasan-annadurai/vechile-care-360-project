import React, { useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Card,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Grid2 as Grid,
  MenuItem,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  TextField,
  Typography,
} from '@mui/material';
import { Add } from '@mui/icons-material';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { apiClient, extractErrorMessage, unwrap } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { formatCurrency, formatDate, formatDateTime } from '../utils/format';

export const ExpensesPage: React.FC = () => {
  const { t } = useTranslation();
  const { activeBranchId, hasPermission } = useAuth();
  const qc = useQueryClient();

  const [open, setOpen] = useState(false);
  const [category, setCategory] = useState('CONSUMABLES');
  const [amount, setAmount] = useState('');
  const [paymentMode, setPaymentMode] = useState('CASH');
  const [vendor, setVendor] = useState('');
  const [notes, setNotes] = useState('');
  const [errorMsg, setErrorMsg] = useState('');

  const { data: expenses } = useQuery({
    queryKey: ['expenses', activeBranchId],
    queryFn: async () => unwrap<Array<{ id: string; category: string; amount: number; expenseDate: string; paymentMode: string; vendor: string; approvalStatus: string; notes: string }>>(await apiClient.get('/expenses')),
  });

  const createMutation = useMutation({
    mutationFn: async () =>
      apiClient.post('/expenses', { category, amount: parseFloat(amount), paymentMode, vendor, notes }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['expenses'] });
      setOpen(false);
      setAmount('');
      setVendor('');
      setNotes('');
      setErrorMsg('');
    },
    onError: (err) => setErrorMsg(extractErrorMessage(err)),
  });

  return (
    <Box>
      <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 2 }}>
        <Typography variant="h5">{t('expense.title')}</Typography>
        {hasPermission('EXPENSE_WRITE') && (
          <Button variant="contained" startIcon={<Add />} onClick={() => setOpen(true)}>{t('expense.newExpense')}</Button>
        )}
      </Box>
      {errorMsg && <Alert severity="error" sx={{ mb: 2 }}>{errorMsg}</Alert>}
      <Card>
        <Table>
          <TableHead>
            <TableRow>
              <TableCell>{t('app.date')}</TableCell>
              <TableCell>{t('expense.category')}</TableCell>
              <TableCell>{t('expense.vendor')}</TableCell>
              <TableCell>{t('expense.paymentMode')}</TableCell>
              <TableCell>{t('app.status')}</TableCell>
              <TableCell align="right">{t('expense.amount')}</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {(!expenses || expenses.length === 0) && (
              <TableRow><TableCell colSpan={6} align="center">{t('app.noData')}</TableCell></TableRow>
            )}
            {(expenses || []).map((e) => (
              <TableRow key={e.id}>
                <TableCell>{formatDate(e.expenseDate)}</TableCell>
                <TableCell>{e.category}</TableCell>
                <TableCell>{e.vendor || '—'}</TableCell>
                <TableCell>{e.paymentMode}</TableCell>
                <TableCell><Chip label={e.approvalStatus} size="small" color={e.approvalStatus === 'APPROVED' ? 'success' : 'warning'} /></TableCell>
                <TableCell align="right" sx={{ fontWeight: 700 }}>{formatCurrency(e.amount)}</TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </Card>

      <Dialog open={open} onClose={() => setOpen(false)} maxWidth="xs" fullWidth>
        <DialogTitle>{t('expense.newExpense')}</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ mt: 1 }}>
            <TextField select label={t('expense.category')} size="small" value={category} onChange={(e) => setCategory(e.target.value)}>
              {['RENT', 'ELECTRICITY', 'WATER', 'SALARIES', 'EQUIPMENT', 'CONSUMABLES', 'CLEANING_MATERIALS', 'MAINTENANCE', 'OTHER'].map((c) => (
                <MenuItem key={c} value={c}>{c}</MenuItem>
              ))}
            </TextField>
            <TextField label={t('expense.amount')} type="number" size="small" value={amount} onChange={(e) => setAmount(e.target.value)} />
            <TextField select label={t('expense.paymentMode')} size="small" value={paymentMode} onChange={(e) => setPaymentMode(e.target.value)}>
              <MenuItem value="CASH">Cash</MenuItem>
              <MenuItem value="UPI">UPI</MenuItem>
              <MenuItem value="BANK_TRANSFER">Bank Transfer</MenuItem>
              <MenuItem value="CARD">Card</MenuItem>
            </TextField>
            <TextField label={t('expense.vendor')} size="small" value={vendor} onChange={(e) => setVendor(e.target.value)} />
            <TextField label={t('app.notes')} size="small" value={notes} onChange={(e) => setNotes(e.target.value)} />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setOpen(false)}>{t('app.cancel')}</Button>
          <Button variant="contained" disabled={!amount || createMutation.isPending} onClick={() => createMutation.mutate()}>{t('app.save')}</Button>
        </DialogActions>
      </Dialog>
    </Box>
  );
};

export const AppointmentsPage: React.FC = () => {
  const { t } = useTranslation();
  const { activeBranchId } = useAuth();
  const qc = useQueryClient();

  const [open, setOpen] = useState(false);
  const [customerId, setCustomerId] = useState('');
  const [vehicleId, setVehicleId] = useState('');
  const [scheduledAt, setScheduledAt] = useState('');
  const [nextDueDate, setNextDueDate] = useState('');
  const [notes, setNotes] = useState('');

  const { data: appointments } = useQuery({
    queryKey: ['appointments', activeBranchId],
    queryFn: async () => unwrap<Array<{ id: string; customerName: string; customerMobile: string; registrationNumber: string; serviceName: string; scheduledAt: string; status: string; nextServiceDueDate?: string }>>(await apiClient.get('/appointments')),
  });

  const { data: vehicles } = useQuery({
    queryKey: ['appt-vehicles'],
    queryFn: async () => unwrap<{ content: Array<{ id: string; customerId: string; registrationNumber: string; customerName: string }> }>(await apiClient.get('/vehicles?size=100')),
    enabled: open,
  });

  const createMutation = useMutation({
    mutationFn: async () =>
      apiClient.post('/appointments', {
        customerId,
        vehicleId,
        scheduledAt: new Date(scheduledAt).toISOString(),
        nextServiceDueDate: nextDueDate || null,
        notes,
      }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['appointments'] });
      setOpen(false);
      setScheduledAt('');
      setNotes('');
    },
  });

  const statusMutation = useMutation({
    mutationFn: async ({ id, status }: { id: string; status: string }) =>
      apiClient.patch(`/appointments/${id}/status`, { status }),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['appointments'] }),
  });

  return (
    <Box>
      <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 2 }}>
        <Typography variant="h5">{t('appointment.title')}</Typography>
        <Button variant="contained" startIcon={<Add />} onClick={() => setOpen(true)}>{t('appointment.newAppointment')}</Button>
      </Box>
      <Card>
        <Table>
          <TableHead>
            <TableRow>
              <TableCell>{t('appointment.scheduledAt')}</TableCell>
              <TableCell>{t('jobCard.customer')}</TableCell>
              <TableCell>{t('jobCard.vehicle')}</TableCell>
              <TableCell>{t('app.status')}</TableCell>
              <TableCell>Next Due</TableCell>
              <TableCell align="right">{t('app.actions')}</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {(!appointments || appointments.length === 0) && (
              <TableRow><TableCell colSpan={6} align="center">{t('app.noData')}</TableCell></TableRow>
            )}
            {(appointments || []).map((a) => (
              <TableRow key={a.id}>
                <TableCell>{formatDateTime(a.scheduledAt)}</TableCell>
                <TableCell>{a.customerName} ({a.customerMobile})</TableCell>
                <TableCell>{a.registrationNumber}</TableCell>
                <TableCell><Chip label={a.status} size="small" /></TableCell>
                <TableCell>{a.nextServiceDueDate ? formatDate(a.nextServiceDueDate) : '—'}</TableCell>
                <TableCell align="right">
                  {a.status === 'SCHEDULED' && (
                    <Stack direction="row" spacing={1} justifyContent="flex-end">
                      <Button size="small" onClick={() => statusMutation.mutate({ id: a.id, status: 'CONFIRMED' })}>Confirm</Button>
                      <Button size="small" color="error" onClick={() => statusMutation.mutate({ id: a.id, status: 'CANCELLED' })}>Cancel</Button>
                    </Stack>
                  )}
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </Card>

      <Dialog open={open} onClose={() => setOpen(false)} maxWidth="sm" fullWidth>
        <DialogTitle>{t('appointment.newAppointment')}</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ mt: 1 }}>
            <TextField select label={t('jobCard.vehicle')} size="small" value={vehicleId} onChange={(e) => {
              const vId = e.target.value;
              setVehicleId(vId);
              const found = vehicles?.content.find((v) => v.id === vId);
              if (found) setCustomerId(found.customerId);
            }}>
              {vehicles?.content.map((v) => <MenuItem key={v.id} value={v.id}>{v.registrationNumber} — {v.customerName}</MenuItem>)}
            </TextField>
            <Grid container spacing={2}>
              <Grid size={{ xs: 6 }}>
                <TextField label={t('appointment.scheduledAt')} type="datetime-local" size="small" fullWidth InputLabelProps={{ shrink: true }} value={scheduledAt} onChange={(e) => setScheduledAt(e.target.value)} />
              </Grid>
              <Grid size={{ xs: 6 }}>
                <TextField label="Next Service Due Date" type="date" size="small" fullWidth InputLabelProps={{ shrink: true }} value={nextDueDate} onChange={(e) => setNextDueDate(e.target.value)} />
              </Grid>
            </Grid>
            <TextField label={t('app.notes')} size="small" value={notes} onChange={(e) => setNotes(e.target.value)} />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setOpen(false)}>{t('app.cancel')}</Button>
          <Button variant="contained" disabled={!vehicleId || !scheduledAt} onClick={() => createMutation.mutate()}>{t('app.save')}</Button>
        </DialogActions>
      </Dialog>
    </Box>
  );
};
