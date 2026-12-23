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
  Divider,
  Drawer,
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
import { Add, Download, Payment as PaymentIcon, Share } from '@mui/icons-material';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { apiClient, extractErrorMessage, unwrap } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import {
  downloadAuthorizedPdf,
  formatCurrency,
  formatDate,
  formatDateTime,
  formatVehicleRegNo,
  openWhatsappShare,
} from '../utils/format';

interface InvoiceDetail {
  id: string;
  invoiceNumber: string;
  invoiceType: string;
  invoiceDate: string;
  status: string;
  customerName: string;
  customerMobile: string;
  registrationNumber: string;
  subtotal: number;
  grandTotal: number;
  paidAmount: number;
  balanceDue: number;
  items: Array<{ id: string; itemType: string; description: string; quantity: number; unitPrice: number; lineTotal: number }>;
  payments: Array<{ id: string; paymentNumber: string; paymentType: string; paymentMethod: string; amount: number; referenceNumber?: string; paymentDate: string }>;
}

const ITEM_TYPE_LABEL: Record<string, string> = {
  PART: 'Spare Parts',
  WELDING: 'Welding Work',
  ENGINEERING: 'Engineering / Lathe Work',
  LABOUR: 'Labour',
  SERVICE: 'Labour',
  WASH: 'Water Wash',
};

export const InvoicesPage: React.FC = () => {
  const { t } = useTranslation();
  const { activeBranchId, hasPermission } = useAuth();
  const qc = useQueryClient();

  const [selectedInv, setSelectedInv] = useState<InvoiceDetail | null>(null);
  const [payOpen, setPayOpen] = useState(false);
  const [createOpen, setCreateOpen] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');

  const [payMethod, setPayMethod] = useState('UPI');
  const [payAmount, setPayAmount] = useState('');
  const [payRef, setPayRef] = useState('');

  const [newCategory, setNewCategory] = useState('LABOUR');
  const [newDesc, setNewDesc] = useState('');
  const [newPrice, setNewPrice] = useState('');
  const [newQty, setNewQty] = useState('1');

  const { data: invoices } = useQuery({
    queryKey: ['invoices', activeBranchId],
    queryFn: async () => unwrap<InvoiceDetail[]>(await apiClient.get('/invoices')),
  });

  const payMutation = useMutation({
    mutationFn: async () => {
      if (!selectedInv) return;
      return apiClient.post(
        `/invoices/${selectedInv.id}/payments`,
        { paymentMethod: payMethod, amount: parseFloat(payAmount), referenceNumber: payRef },
        { headers: { 'Idempotency-Key': crypto.randomUUID() } }
      );
    },
    onSuccess: async () => {
      qc.invalidateQueries({ queryKey: ['invoices'] });
      if (selectedInv) {
        const refreshed = unwrap<InvoiceDetail>(await apiClient.get(`/invoices/${selectedInv.id}`));
        setSelectedInv(refreshed);
      }
      setPayOpen(false);
      setPayAmount('');
      setPayRef('');
      setErrorMsg('');
    },
    onError: (err) => setErrorMsg(extractErrorMessage(err)),
  });

  const createMutation = useMutation({
    mutationFn: async () =>
      unwrap<InvoiceDetail>(
        await apiClient.post('/invoices', {
          invoiceType: 'NON_GST_BILL',
          items: [{
            itemType: newCategory,
            description: newDesc.trim(),
            quantity: parseFloat(newQty || '1'),
            unitPrice: parseFloat(newPrice || '0'),
            discountAmount: 0,
            taxRate: 0,
          }],
        })
      ),
    onSuccess: (inv) => {
      qc.invalidateQueries({ queryKey: ['invoices'] });
      setCreateOpen(false);
      setNewDesc('');
      setNewPrice('');
      setNewQty('1');
      setSelectedInv(inv);
    },
    onError: (err) => setErrorMsg(extractErrorMessage(err)),
  });

  const groupedItems = (items: InvoiceDetail['items']) => {
    const groups: Array<{ label: string; rows: InvoiceDetail['items'] }> = [];
    const order = ['PART', 'WELDING', 'ENGINEERING', 'LABOUR', 'WASH'];
    for (const key of order) {
      const rows = items.filter((it) => {
        const type = (it.itemType || '').toUpperCase();
        return key === 'LABOUR' ? type === 'LABOUR' || type === 'SERVICE' : type === key;
      });
      if (rows.length > 0) {
        groups.push({ label: ITEM_TYPE_LABEL[key] || key, rows });
      }
    }
    const other = items.filter((it) => !['PART', 'WELDING', 'ENGINEERING', 'LABOUR', 'SERVICE', 'WASH'].includes((it.itemType || '').toUpperCase()));
    if (other.length > 0) groups.push({ label: 'Other', rows: other });
    return groups;
  };

  return (
    <Box>
      <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 2, flexWrap: 'wrap', gap: 1 }}>
        <Typography variant="h5">{t('billing.invoicesTitle')}</Typography>
        {hasPermission('INVOICE_ISSUE') && (
          <Button variant="contained" startIcon={<Add />} onClick={() => setCreateOpen(true)}>
            {t('billing.generateInvoice')}
          </Button>
        )}
      </Box>

      {errorMsg && <Alert severity="error" sx={{ mb: 2 }}>{errorMsg}</Alert>}

      <Card>
        <Table>
          <TableHead>
            <TableRow>
              <TableCell>{t('billing.invoiceNumber')}</TableCell>
              <TableCell>{t('jobCard.customer')} / {t('jobCard.vehicle')}</TableCell>
              <TableCell>{t('app.date')}</TableCell>
              <TableCell>{t('app.status')}</TableCell>
              <TableCell>{t('app.total')}</TableCell>
              <TableCell>{t('billing.balanceDue')}</TableCell>
              <TableCell align="right">{t('app.actions')}</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {(!invoices || invoices.length === 0) && (
              <TableRow><TableCell colSpan={7} align="center">{t('app.noData')}</TableCell></TableRow>
            )}
            {(invoices || []).map((inv) => (
              <TableRow key={inv.id} hover onClick={() => setSelectedInv(inv)} sx={{ cursor: 'pointer' }}>
                <TableCell sx={{ fontWeight: 700 }}>{inv.invoiceNumber}</TableCell>
                <TableCell>
                  {inv.customerName}
                  {inv.registrationNumber && (
                    <Typography variant="caption" color="text.secondary" display="block">
                      {formatVehicleRegNo(inv.registrationNumber)}
                    </Typography>
                  )}
                </TableCell>
                <TableCell>{formatDate(inv.invoiceDate)}</TableCell>
                <TableCell>
                  <Chip
                    label={inv.status}
                    size="small"
                    color={inv.status === 'PAID' ? 'success' : inv.status === 'CANCELLED' ? 'error' : 'warning'}
                  />
                </TableCell>
                <TableCell>{formatCurrency(inv.grandTotal)}</TableCell>
                <TableCell sx={{ fontWeight: 700, color: inv.balanceDue > 0 ? 'error.main' : 'success.main' }}>
                  {formatCurrency(inv.balanceDue)}
                </TableCell>
                <TableCell align="right" onClick={(e) => e.stopPropagation()}>
                  <Button size="small" startIcon={<Download />} onClick={() => downloadAuthorizedPdf(`/invoices/${inv.id}/pdf`, `${inv.invoiceNumber}.pdf`)}>
                    PDF
                  </Button>
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </Card>

      {/* Bill Detail & Payment Drawer */}
      <Drawer anchor="right" open={Boolean(selectedInv)} onClose={() => setSelectedInv(null)} sx={{ '& .MuiDrawer-paper': { width: { xs: '100%', sm: 540 }, p: 3 } }}>
        {selectedInv && (
          <Box>
            <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
              <Typography variant="h6">{selectedInv.invoiceNumber}</Typography>
              <Button size="small" onClick={() => setSelectedInv(null)}>{t('app.close')}</Button>
            </Box>
            <Typography variant="body2" color="text.secondary">
              {formatDate(selectedInv.invoiceDate)}
            </Typography>
            <Typography variant="body2" fontWeight={600} sx={{ mt: 1 }}>
              {selectedInv.customerName}{selectedInv.customerMobile ? ` (${selectedInv.customerMobile})` : ''}
              {selectedInv.registrationNumber ? ` • ${formatVehicleRegNo(selectedInv.registrationNumber)}` : ''}
            </Typography>

            <Stack direction="row" spacing={1} sx={{ my: 2 }} flexWrap="wrap">
              <Button variant="outlined" size="small" startIcon={<Download />} onClick={() => downloadAuthorizedPdf(`/invoices/${selectedInv.id}/pdf`, `${selectedInv.invoiceNumber}.pdf`)}>
                {t('app.downloadPdf')}
              </Button>
              <Button
                variant="outlined"
                size="small"
                color="success"
                startIcon={<Share />}
                onClick={() =>
                  openWhatsappShare(
                    selectedInv.customerMobile,
                    `Bill ${selectedInv.invoiceNumber} from VehicleCare 360: Total ${formatCurrency(selectedInv.grandTotal)}, Balance Due ${formatCurrency(selectedInv.balanceDue)}.`
                  )
                }
              >
                {t('app.shareWhatsapp')}
              </Button>
              {hasPermission('PAYMENT_RECORD') && selectedInv.balanceDue > 0 && selectedInv.status !== 'CANCELLED' && (
                <Button
                  variant="contained"
                  size="small"
                  startIcon={<PaymentIcon />}
                  onClick={() => {
                    setPayAmount(String(selectedInv.balanceDue));
                    setPayOpen(true);
                  }}
                >
                  {t('billing.recordPayment')}
                </Button>
              )}
            </Stack>

            <Divider sx={{ my: 1.5 }} />
            <Stack spacing={1.5} sx={{ mb: 2 }}>
              {groupedItems(selectedInv.items).map((grp) => (
                <Box key={grp.label}>
                  <Typography variant="caption" fontWeight={700} color="primary.main">{grp.label}</Typography>
                  {grp.rows.map((item) => (
                    <Box key={item.id} sx={{ display: 'flex', justifyContent: 'space-between', py: 0.25 }}>
                      <Typography variant="body2">{item.description} (×{item.quantity})</Typography>
                      <Typography variant="body2" fontWeight={600}>{formatCurrency(item.lineTotal)}</Typography>
                    </Box>
                  ))}
                </Box>
              ))}
            </Stack>
            <Divider sx={{ my: 1.5 }} />
            <Typography variant="h6">{t('app.total')}: {formatCurrency(selectedInv.grandTotal)}</Typography>
            <Typography variant="body2" color="success.main">{t('billing.paidAmount')}: {formatCurrency(selectedInv.paidAmount)}</Typography>
            <Typography variant="body1" fontWeight={700} color="error.main">{t('billing.balanceDue')}: {formatCurrency(selectedInv.balanceDue)}</Typography>

            <Divider sx={{ my: 2 }} />
            <Typography variant="subtitle1" gutterBottom>Payments ({selectedInv.payments.length})</Typography>
            <Stack spacing={1}>
              {selectedInv.payments.map((p) => (
                <Card key={p.id} variant="outlined">
                  <CardContent sx={{ py: 1, '&:last-child': { pb: 1 }, display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                    <Box>
                      <Typography variant="subtitle2">{p.paymentNumber} • {p.paymentMethod}</Typography>
                      <Typography variant="caption" color="text.secondary">{formatDateTime(p.paymentDate)} {p.referenceNumber ? `• ${p.referenceNumber}` : ''}</Typography>
                    </Box>
                    <Stack direction="row" spacing={1} alignItems="center">
                      <Typography variant="subtitle2" color="success.main">{formatCurrency(p.amount)}</Typography>
                      <Button size="small" onClick={() => downloadAuthorizedPdf(`/payments/${p.id}/receipt-pdf`, `${p.paymentNumber}.pdf`)}>Receipt</Button>
                    </Stack>
                  </CardContent>
                </Card>
              ))}
            </Stack>
          </Box>
        )}
      </Drawer>

      {/* Record Payment Dialog */}
      <Dialog open={payOpen} onClose={() => setPayOpen(false)} maxWidth="xs" fullWidth>
        <DialogTitle>{t('billing.recordPayment')}</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ mt: 1 }}>
            <TextField select label={t('billing.paymentMethod')} size="small" value={payMethod} onChange={(e) => setPayMethod(e.target.value)}>
              <MenuItem value="CASH">Cash</MenuItem>
              <MenuItem value="UPI">UPI</MenuItem>
              <MenuItem value="BANK_TRANSFER">Bank Transfer</MenuItem>
              <MenuItem value="CARD">Card</MenuItem>
              <MenuItem value="OTHER">Other</MenuItem>
            </TextField>
            <TextField label={t('billing.paymentAmount')} type="number" size="small" value={payAmount} onChange={(e) => setPayAmount(e.target.value)} />
            <TextField label={t('billing.referenceNumber')} size="small" value={payRef} onChange={(e) => setPayRef(e.target.value)} />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setPayOpen(false)}>{t('app.cancel')}</Button>
          <Button variant="contained" disabled={!payAmount || payMutation.isPending} onClick={() => payMutation.mutate()}>{t('app.save')}</Button>
        </DialogActions>
      </Dialog>

      {/* Direct Customer Bill Dialog (NO GST) */}
      <Dialog open={createOpen} onClose={() => setCreateOpen(false)} maxWidth="sm" fullWidth>
        <DialogTitle>{t('billing.generateInvoice')}</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ mt: 1 }}>
            <TextField select label="Category" size="small" fullWidth value={newCategory} onChange={(e) => setNewCategory(e.target.value)}>
              <MenuItem value="PART">Spare Parts</MenuItem>
              <MenuItem value="WELDING">Welding Work</MenuItem>
              <MenuItem value="ENGINEERING">Engineering / Lathe Work</MenuItem>
              <MenuItem value="LABOUR">Labour</MenuItem>
            </TextField>
            <TextField label="Description" size="small" value={newDesc} onChange={(e) => setNewDesc(e.target.value)} />
            <Grid container spacing={2}>
              <Grid size={{ xs: 6 }}>
                <TextField label="Qty" type="number" size="small" fullWidth value={newQty} onChange={(e) => setNewQty(e.target.value)} />
              </Grid>
              <Grid size={{ xs: 6 }}>
                <TextField label="Price (₹)" type="number" size="small" fullWidth value={newPrice} onChange={(e) => setNewPrice(e.target.value)} />
              </Grid>
            </Grid>
            <Typography variant="subtitle2" color="primary.main">
              Total: {formatCurrency((parseFloat(newQty || '1') || 0) * (parseFloat(newPrice || '0') || 0))}
            </Typography>
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setCreateOpen(false)}>{t('app.cancel')}</Button>
          <Button variant="contained" disabled={!newDesc.trim() || !newPrice || createMutation.isPending} onClick={() => createMutation.mutate()}>
            {t('app.create')}
          </Button>
        </DialogActions>
      </Dialog>
    </Box>
  );
};
