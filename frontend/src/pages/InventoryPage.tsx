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
import { Add, SwapHoriz } from '@mui/icons-material';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { apiClient, extractErrorMessage, unwrap } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { formatCurrency, formatDateTime } from '../utils/format';

interface InventoryRow {
  sparePartId: string;
  partCode: string;
  name: string;
  brand: string;
  purchasePrice: number;
  sellingPrice: number;
  currentStock: number;
  minStock: number;
  binLocation: string | null;
  lowStock: boolean;
  stockValue: number;
}

export const InventoryPage: React.FC = () => {
  const { t } = useTranslation();
  const { activeBranchId, hasPermission, user } = useAuth();
  const qc = useQueryClient();

  const [tab, setTab] = useState(0);
  const [partOpen, setPartOpen] = useState(false);
  const [txOpen, setTxOpen] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');

  const [partCode, setPartCode] = useState('');
  const [partName, setPartName] = useState('');
  const [brand, setBrand] = useState('');
  const [purchasePrice, setPurchasePrice] = useState('');
  const [sellingPrice, setSellingPrice] = useState('');
  const [initialStock, setInitialStock] = useState('0');
  const [minStock, setMinStock] = useState('3');

  const [txPartId, setTxPartId] = useState('');
  const [txType, setTxType] = useState('PURCHASE');
  const [txQty, setTxQty] = useState('1');
  const [txTargetBranchId, setTxTargetBranchId] = useState('');
  const [txNotes, setTxNotes] = useState('');

  const { data: invSummary } = useQuery({
    queryKey: ['inventory', activeBranchId],
    queryFn: async () => unwrap<{ items: InventoryRow[]; totalValuation: number; lowStockCount: number }>(await apiClient.get('/inventory')),
  });

  const { data: ledger } = useQuery({
    queryKey: ['inventory-tx', activeBranchId],
    queryFn: async () => unwrap<{ content: Array<{ id: string; partLabel: string; transactionType: string; quantityDelta: number; balanceAfter: number; notes: string; createdAt: string }> }>(await apiClient.get('/inventory/transactions')),
    enabled: tab === 1,
  });

  const partMutation = useMutation({
    mutationFn: async () =>
      apiClient.post('/spare-parts', {
        partCode,
        name: partName,
        brand,
        purchasePrice: parseFloat(purchasePrice || '0'),
        sellingPrice: parseFloat(sellingPrice || '0'),
        initialStock: parseFloat(initialStock || '0'),
        minStock: parseFloat(minStock || '2'),
      }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['inventory'] });
      setPartOpen(false);
      setPartCode('');
      setPartName('');
      setErrorMsg('');
    },
    onError: (err) => setErrorMsg(extractErrorMessage(err)),
  });

  const txMutation = useMutation({
    mutationFn: async () =>
      apiClient.post('/inventory/transactions', {
        sparePartId: txPartId,
        transactionType: txType,
        quantity: parseFloat(txQty),
        targetBranchId: txType === 'TRANSFER' ? txTargetBranchId : null,
        notes: txNotes,
      }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['inventory'] });
      qc.invalidateQueries({ queryKey: ['inventory-tx'] });
      setTxOpen(false);
      setTxNotes('');
      setErrorMsg('');
    },
    onError: (err) => setErrorMsg(extractErrorMessage(err)),
  });

  return (
    <Box>
      <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 2, flexWrap: 'wrap', gap: 1 }}>
        <Box>
          <Typography variant="h5">{t('inventory.title')}</Typography>
          {invSummary && (
            <Typography variant="caption" color="text.secondary">
              Valuation: {formatCurrency(invSummary.totalValuation)} • {t('inventory.lowStock')}: {invSummary.lowStockCount}
            </Typography>
          )}
        </Box>
        {hasPermission('INVENTORY_WRITE') && (
          <Stack direction="row" spacing={1}>
            <Button variant="outlined" startIcon={<SwapHoriz />} onClick={() => setTxOpen(true)}>
              {t('inventory.stockTransaction')}
            </Button>
            <Button variant="contained" startIcon={<Add />} onClick={() => setPartOpen(true)}>
              {t('inventory.addPart')}
            </Button>
          </Stack>
        )}
      </Box>

      {errorMsg && <Alert severity="error" sx={{ mb: 2 }}>{errorMsg}</Alert>}

      <Tabs value={tab} onChange={(_, v) => setTab(v)} sx={{ mb: 2 }}>
        <Tab label={t('inventory.title')} />
        <Tab label={t('inventory.ledger')} />
      </Tabs>

      {tab === 0 ? (
        <Card>
          <Table>
            <TableHead>
              <TableRow>
                <TableCell>{t('inventory.partCode')}</TableCell>
                <TableCell>{t('inventory.partName')}</TableCell>
                <TableCell>{t('inventory.currentStock')}</TableCell>
                <TableCell>{t('inventory.minStock')}</TableCell>
                <TableCell>{t('inventory.purchasePrice')}</TableCell>
                <TableCell>{t('inventory.sellingPrice')}</TableCell>
                <TableCell>{t('app.status')}</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {(invSummary?.items || []).map((row) => (
                <TableRow key={row.sparePartId} hover>
                  <TableCell sx={{ fontWeight: 600 }}>{row.partCode}</TableCell>
                  <TableCell>{row.name} {row.brand ? `(${row.brand})` : ''}</TableCell>
                  <TableCell sx={{ fontWeight: 700 }}>{row.currentStock}</TableCell>
                  <TableCell>{row.minStock}</TableCell>
                  <TableCell>{formatCurrency(row.purchasePrice)}</TableCell>
                  <TableCell>{formatCurrency(row.sellingPrice)}</TableCell>
                  <TableCell>
                    {row.lowStock ? <Chip label={t('inventory.lowStock')} color="error" size="small" /> : <Chip label="OK" color="success" size="small" variant="outlined" />}
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </Card>
      ) : (
        <Card>
          <Table>
            <TableHead>
              <TableRow>
                <TableCell>{t('app.date')}</TableCell>
                <TableCell>{t('inventory.partName')}</TableCell>
                <TableCell>Type</TableCell>
                <TableCell>Delta</TableCell>
                <TableCell>Balance After</TableCell>
                <TableCell>{t('app.notes')}</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {(ledger?.content || []).map((tx) => (
                <TableRow key={tx.id}>
                  <TableCell>{formatDateTime(tx.createdAt)}</TableCell>
                  <TableCell>{tx.partLabel}</TableCell>
                  <TableCell><Chip label={tx.transactionType} size="small" /></TableCell>
                  <TableCell sx={{ color: tx.quantityDelta >= 0 ? 'success.main' : 'error.main', fontWeight: 700 }}>
                    {tx.quantityDelta >= 0 ? `+${tx.quantityDelta}` : tx.quantityDelta}
                  </TableCell>
                  <TableCell>{tx.balanceAfter}</TableCell>
                  <TableCell>{tx.notes || '—'}</TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </Card>
      )}

      {/* Add Spare Part */}
      <Dialog open={partOpen} onClose={() => setPartOpen(false)} maxWidth="sm" fullWidth>
        <DialogTitle>{t('inventory.addPart')}</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ mt: 1 }}>
            <Grid container spacing={2}>
              <Grid size={{ xs: 5 }}><TextField label={t('inventory.partCode')} size="small" fullWidth value={partCode} onChange={(e) => setPartCode(e.target.value)} /></Grid>
              <Grid size={{ xs: 7 }}><TextField label={t('inventory.partName')} size="small" fullWidth value={partName} onChange={(e) => setPartName(e.target.value)} /></Grid>
            </Grid>
            <TextField label={t('inventory.brand')} size="small" value={brand} onChange={(e) => setBrand(e.target.value)} />
            <Grid container spacing={2}>
              <Grid size={{ xs: 6 }}><TextField label={t('inventory.purchasePrice')} type="number" size="small" fullWidth value={purchasePrice} onChange={(e) => setPurchasePrice(e.target.value)} /></Grid>
              <Grid size={{ xs: 6 }}><TextField label={t('inventory.sellingPrice')} type="number" size="small" fullWidth value={sellingPrice} onChange={(e) => setSellingPrice(e.target.value)} /></Grid>
            </Grid>
            <Grid container spacing={2}>
              <Grid size={{ xs: 6 }}><TextField label="Opening Stock" type="number" size="small" fullWidth value={initialStock} onChange={(e) => setInitialStock(e.target.value)} /></Grid>
              <Grid size={{ xs: 6 }}><TextField label={t('inventory.minStock')} type="number" size="small" fullWidth value={minStock} onChange={(e) => setMinStock(e.target.value)} /></Grid>
            </Grid>
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setPartOpen(false)}>{t('app.cancel')}</Button>
          <Button variant="contained" disabled={!partCode || !partName || partMutation.isPending} onClick={() => partMutation.mutate()}>{t('app.save')}</Button>
        </DialogActions>
      </Dialog>

      {/* Stock Transaction */}
      <Dialog open={txOpen} onClose={() => setTxOpen(false)} maxWidth="xs" fullWidth>
        <DialogTitle>{t('inventory.stockTransaction')}</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ mt: 1 }}>
            <TextField select label={t('inventory.partName')} size="small" value={txPartId} onChange={(e) => setTxPartId(e.target.value)}>
              {(invSummary?.items || []).map((i) => <MenuItem key={i.sparePartId} value={i.sparePartId}>{i.partCode} — {i.name} ({i.currentStock})</MenuItem>)}
            </TextField>
            <TextField select label="Transaction Type" size="small" value={txType} onChange={(e) => setTxType(e.target.value)}>
              <MenuItem value="PURCHASE">Purchase / Stock In</MenuItem>
              <MenuItem value="RETURN">Customer / Job Return</MenuItem>
              <MenuItem value="ADJUSTMENT">Stock Adjustment (+/-)</MenuItem>
              <MenuItem value="TRANSFER">Branch Transfer</MenuItem>
            </TextField>
            {txType === 'TRANSFER' && (
              <TextField select label="Target Branch" size="small" value={txTargetBranchId} onChange={(e) => setTxTargetBranchId(e.target.value)}>
                {(user?.branches || []).filter((b) => b.id !== activeBranchId).map((b) => <MenuItem key={b.id} value={b.id}>{b.name}</MenuItem>)}
              </TextField>
            )}
            <TextField label="Quantity" type="number" size="small" value={txQty} onChange={(e) => setTxQty(e.target.value)} />
            <TextField label={t('app.notes')} size="small" value={txNotes} onChange={(e) => setTxNotes(e.target.value)} />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setTxOpen(false)}>{t('app.cancel')}</Button>
          <Button variant="contained" disabled={!txPartId || txMutation.isPending} onClick={() => txMutation.mutate()}>{t('app.save')}</Button>
        </DialogActions>
      </Dialog>
    </Box>
  );
};
