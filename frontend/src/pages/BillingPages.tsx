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
import { downloadAuthorizedPdf, formatCurrency, formatDate, formatDateTime, openWhatsappShare } from '../utils/format';

interface EstimateDto {
  id: string;
  estimateNumber: string;
  customerName: string;
  customerMobile: string;
  registrationNumber: string;
  status: string;
  grandTotal: number;
  validUntil: string;
}

interface InvoiceDetail {
  id: string;
  invoiceNumber: string;
  invoiceType: string;
  supplyType: string;
  placeOfSupplyState: string;
  invoiceDate: string;
  status: string;
  customerName: string;
  customerMobile: string;
  registrationNumber: string;
  subtotal: number;
  discountAmount: number;
  taxableAmount: number;
  cgstAmount: number;
  sgstAmount: number;
  igstAmount: number;
  grandTotal: number;
  paidAmount: number;
  balanceDue: number;
  items: Array<{ id: string; description: string; quantity: number; unitPrice: number; taxRate: number; lineTotal: number }>;
  payments: Array<{ id: string; paymentNumber: string; paymentType: string; paymentMethod: string; amount: number; referenceNumber?: string; paymentDate: string }>;
}

export const EstimatesPage: React.FC = () => {
  const { t } = useTranslation();
  const { activeBranchId, hasPermission } = useAuth();
  const qc = useQueryClient();

  const { data: estimates } = useQuery({
    queryKey: ['estimates', activeBranchId],
    queryFn: async () => unwrap<EstimateDto[]>(await apiClient.get('/estimates')),
  });

  const convertMutation = useMutation({
    mutationFn: async (estimateId: string) => apiClient.post('/invoices', { estimateId }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['estimates'] });
      qc.invalidateQueries({ queryKey: ['invoices'] });
    },
  });

  return (
    <Box>
      <Typography variant="h5" sx={{ mb: 2 }}>{t('billing.estimatesTitle')}</Typography>
      <Card>
        <Table>
          <TableHead>
            <TableRow>
              <TableCell>Estimate #</TableCell>
              <TableCell>{t('jobCard.customer')}</TableCell>
              <TableCell>{t('jobCard.vehicle')}</TableCell>
              <TableCell>{t('app.status')}</TableCell>
              <TableCell>{t('billing.grandTotal')}</TableCell>
              <TableCell align="right">{t('app.actions')}</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {(!estimates || estimates.length === 0) && (
              <TableRow><TableCell colSpan={6} align="center">{t('app.noData')}</TableCell></TableRow>
            )}
            {(estimates || []).map((e) => (
              <TableRow key={e.id} hover>
                <TableCell sx={{ fontWeight: 700 }}>{e.estimateNumber}</TableCell>
                <TableCell>{e.customerName} ({e.customerMobile})</TableCell>
                <TableCell>{e.registrationNumber}</TableCell>
                <TableCell><Chip label={e.status} size="small" /></TableCell>
                <TableCell>{formatCurrency(e.grandTotal)}</TableCell>
                <TableCell align="right">
                  <Stack direction="row" spacing={1} justifyContent="flex-end">
                    <Button size="small" startIcon={<Download />} onClick={() => downloadAuthorizedPdf(`/estimates/${e.id}/pdf`, `${e.estimateNumber}.pdf`)}>
                      PDF
                    </Button>
                    {hasPermission('INVOICE_ISSUE') && e.status !== 'CONVERTED' && (
                      <Button size="small" variant="contained" onClick={() => convertMutation.mutate(e.id)}>
                        {t('billing.generateInvoice')}
                      </Button>
                    )}
                  </Stack>
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </Card>
    </Box>
  );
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

  const [newDesc, setNewDesc] = useState('');
  const [newPrice, setNewPrice] = useState('');
  const [newQty, setNewQty] = useState('1');
  const [newTaxRate, setNewTaxRate] = useState('18');
  const [invoiceType, setInvoiceType] = useState('GST_TAX_INVOICE');
  const [supplyType, setSupplyType] = useState('INTRA_STATE');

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
          invoiceType,
          supplyType,
          items: [{ itemType: 'SERVICE', description: newDesc, quantity: parseFloat(newQty || '1'), unitPrice: parseFloat(newPrice || '0'), discountAmount: 0, taxRate: parseFloat(newTaxRate || '18') }],
        })
      ),
    onSuccess: (inv) => {
      qc.invalidateQueries({ queryKey: ['invoices'] });
      setCreateOpen(false);
      setNewDesc('');
      setNewPrice('');
      setSelectedInv(inv);
    },
    onError: (err) => setErrorMsg(extractErrorMessage(err)),
  });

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
              <TableCell>{t('billing.grandTotal')}</TableCell>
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
                  {inv.registrationNumber && <Typography variant="caption" color="text.secondary" display="block">{inv.registrationNumber}</Typography>}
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

      {/* Invoice Detail & Payment Drawer */}
      <Drawer anchor="right" open={Boolean(selectedInv)} onClose={() => setSelectedInv(null)} sx={{ '& .MuiDrawer-paper': { width: { xs: '100%', sm: 540 }, p: 3 } }}>
        {selectedInv && (
          <Box>
            <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
              <Typography variant="h6">{selectedInv.invoiceNumber}</Typography>
              <Button size="small" onClick={() => setSelectedInv(null)}>{t('app.close')}</Button>
            </Box>
            <Typography variant="body2" color="text.secondary">
              {selectedInv.invoiceType} • {selectedInv.supplyType} • {formatDate(selectedInv.invoiceDate)}
            </Typography>
            <Typography variant="body2" fontWeight={600} sx={{ mt: 1 }}>
              {selectedInv.customerName} ({selectedInv.customerMobile}) {selectedInv.registrationNumber ? `• ${selectedInv.registrationNumber}` : ''}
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
                    `Invoice ${selectedInv.invoiceNumber} from VehicleCare 360: Total ${formatCurrency(selectedInv.grandTotal)}, Balance Due ${formatCurrency(selectedInv.balanceDue)}.`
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
            <Stack spacing={0.75} sx={{ mb: 2 }}>
              {selectedInv.items.map((item) => (
                <Box key={item.id} sx={{ display: 'flex', justifyContent: 'space-between' }}>
                  <Typography variant="body2">{item.description} (×{item.quantity} @ {item.taxRate}%)</Typography>
                  <Typography variant="body2" fontWeight={600}>{formatCurrency(item.lineTotal)}</Typography>
                </Box>
              ))}
            </Stack>
            <Divider sx={{ my: 1.5 }} />
            <Typography variant="body2">{t('billing.taxable')}: {formatCurrency(selectedInv.taxableAmount)}</Typography>
            {selectedInv.supplyType === 'INTRA_STATE' ? (
              <Typography variant="body2">{t('billing.cgst')}: {formatCurrency(selectedInv.cgstAmount)} | {t('billing.sgst')}: {formatCurrency(selectedInv.sgstAmount)}</Typography>
            ) : (
              <Typography variant="body2">{t('billing.igst')}: {formatCurrency(selectedInv.igstAmount)}</Typography>
            )}
            <Typography variant="h6" sx={{ mt: 1 }}>{t('billing.grandTotal')}: {formatCurrency(selectedInv.grandTotal)}</Typography>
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

      {/* Direct Invoice Dialog */}
      <Dialog open={createOpen} onClose={() => setCreateOpen(false)} maxWidth="sm" fullWidth>
        <DialogTitle>{t('billing.generateInvoice')}</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ mt: 1 }}>
            <Grid container spacing={2}>
              <Grid size={{ xs: 6 }}>
                <TextField select label={t('billing.invoiceType')} size="small" fullWidth value={invoiceType} onChange={(e) => setInvoiceType(e.target.value)}>
                  <MenuItem value="GST_TAX_INVOICE">GST Tax Invoice</MenuItem>
                  <MenuItem value="NON_GST_BILL">Non-GST Bill</MenuItem>
                  <MenuItem value="PRO_FORMA">Pro Forma</MenuItem>
                </TextField>
              </Grid>
              <Grid size={{ xs: 6 }}>
                <TextField select label={t('billing.supplyType')} size="small" fullWidth value={supplyType} onChange={(e) => setSupplyType(e.target.value)}>
                  <MenuItem value="INTRA_STATE">Intra-State (CGST + SGST)</MenuItem>
                  <MenuItem value="INTER_STATE">Inter-State (IGST)</MenuItem>
                </TextField>
              </Grid>
            </Grid>
            <TextField label="Service / Item Description" size="small" value={newDesc} onChange={(e) => setNewDesc(e.target.value)} />
            <Grid container spacing={2}>
              <Grid size={{ xs: 4 }}>
                <TextField label="Qty" type="number" size="small" fullWidth value={newQty} onChange={(e) => setNewQty(e.target.value)} />
              </Grid>
              <Grid size={{ xs: 4 }}>
                <TextField label="Unit Price" type="number" size="small" fullWidth value={newPrice} onChange={(e) => setNewPrice(e.target.value)} />
              </Grid>
              <Grid size={{ xs: 4 }}>
                <TextField label="GST %" type="number" size="small" fullWidth value={newTaxRate} onChange={(e) => setNewTaxRate(e.target.value)} />
              </Grid>
            </Grid>
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setCreateOpen(false)}>{t('app.cancel')}</Button>
          <Button variant="contained" disabled={!newDesc || !newPrice || createMutation.isPending} onClick={() => createMutation.mutate()}>
            {t('app.create')}
          </Button>
        </DialogActions>
      </Dialog>
    </Box>
  );
};
