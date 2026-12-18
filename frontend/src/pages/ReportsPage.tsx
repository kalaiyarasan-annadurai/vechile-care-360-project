import React, { useState } from 'react';
import {
  Box,
  Card,
  CardContent,
  Checkbox,
  FormControlLabel,
  Grid2 as Grid,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  TextField,
  Typography,
} from '@mui/material';
import { useQuery } from '@tanstack/react-query';
import dayjs from 'dayjs';
import { Bar, BarChart, CartesianGrid, Legend, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { useTranslation } from 'react-i18next';
import { apiClient, unwrap } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { formatCurrency } from '../utils/format';

interface RevenueReport {
  totalBilledRevenue: number;
  totalPaymentsCollected: number;
  totalOutstanding: number;
  totalApprovedExpenses: number;
  netCashAfterExpenses: number;
  revenueByCategory: Array<{ name: string; amount: number }>;
  paymentsByMethod: Array<{ name: string; amount: number }>;
  dailySeries: Array<{ date: string; billed: number; collected: number }>;
  branchComparison: Array<{ branchId: string; branchName: string; jobCards: number; billedRevenue: number; collectedCash: number }>;
}

interface ServicePerformance {
  mechanicStats: Array<{ mechanicName: string; totalAssigned: number; delivered: number }>;
  popularServices: Array<{ name: string; count: number }>;
  repeatCustomerVehicles: number;
}

export const ReportsPage: React.FC = () => {
  const { t } = useTranslation();
  const { activeBranchId, hasPermission, user } = useAuth();
  const isOwner = Boolean(user?.roles.includes('OWNER'));

  const [from, setFrom] = useState(dayjs().subtract(30, 'day').format('YYYY-MM-DD'));
  const [to, setTo] = useState(dayjs().format('YYYY-MM-DD'));
  const [allBranches, setAllBranches] = useState(false);

  const { data: rev } = useQuery({
    queryKey: ['report-revenue', activeBranchId, from, to, allBranches],
    queryFn: async () => unwrap<RevenueReport>(await apiClient.get(`/reports/revenue?from=${from}&to=${to}&allBranches=${allBranches}`)),
    enabled: hasPermission('REPORT_VIEW_FINANCIAL'),
  });

  const { data: perf } = useQuery({
    queryKey: ['report-perf', activeBranchId],
    queryFn: async () => unwrap<ServicePerformance>(await apiClient.get('/reports/service-performance')),
    enabled: hasPermission('REPORT_VIEW_OPS') || hasPermission('REPORT_VIEW_FINANCIAL'),
  });

  return (
    <Box>
      <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 2.5, flexWrap: 'wrap', gap: 1.5 }}>
        <Typography variant="h5">{t('nav.reports')}</Typography>
        <Box sx={{ display: 'flex', gap: 1.5, alignItems: 'center', flexWrap: 'wrap' }}>
          <TextField type="date" size="small" label="From" InputLabelProps={{ shrink: true }} value={from} onChange={(e) => setFrom(e.target.value)} />
          <TextField type="date" size="small" label="To" InputLabelProps={{ shrink: true }} value={to} onChange={(e) => setTo(e.target.value)} />
          {isOwner && (
            <FormControlLabel
              control={<Checkbox checked={allBranches} onChange={(e) => setAllBranches(e.target.checked)} />}
              label="All Branches (Consolidated)"
            />
          )}
        </Box>
      </Box>

      {rev && (
        <>
          <Grid container spacing={2} sx={{ mb: 2.5 }}>
            <Grid size={{ xs: 6, md: 2.4 }}>
              <Card><CardContent><Typography variant="caption" color="text.secondary">Billed Revenue</Typography><Typography variant="h6">{formatCurrency(rev.totalBilledRevenue)}</Typography></CardContent></Card>
            </Grid>
            <Grid size={{ xs: 6, md: 2.4 }}>
              <Card><CardContent><Typography variant="caption" color="text.secondary">Cash Collected</Typography><Typography variant="h6" color="success.main">{formatCurrency(rev.totalPaymentsCollected)}</Typography></CardContent></Card>
            </Grid>
            <Grid size={{ xs: 6, md: 2.4 }}>
              <Card><CardContent><Typography variant="caption" color="text.secondary">Outstanding</Typography><Typography variant="h6" color="error.main">{formatCurrency(rev.totalOutstanding)}</Typography></CardContent></Card>
            </Grid>
            <Grid size={{ xs: 6, md: 2.4 }}>
              <Card><CardContent><Typography variant="caption" color="text.secondary">Approved Expenses</Typography><Typography variant="h6" color="warning.main">{formatCurrency(rev.totalApprovedExpenses)}</Typography></CardContent></Card>
            </Grid>
            <Grid size={{ xs: 12, md: 2.4 }}>
              <Card><CardContent><Typography variant="caption" color="text.secondary">Net Cash (Collected - Exp)</Typography><Typography variant="h6" color="primary.main">{formatCurrency(rev.netCashAfterExpenses)}</Typography></CardContent></Card>
            </Grid>
          </Grid>

          <Grid container spacing={2} sx={{ mb: 2.5 }}>
            <Grid size={{ xs: 12, md: 7 }}>
              <Card>
                <CardContent>
                  <Typography variant="subtitle1" gutterBottom>Billed Revenue vs Collected Cash</Typography>
                  <Box sx={{ height: 280 }}>
                    <ResponsiveContainer width="100%" height="100%">
                      <BarChart data={rev.dailySeries}>
                        <CartesianGrid strokeDasharray="3 3" />
                        <XAxis dataKey="date" />
                        <YAxis />
                        <Tooltip />
                        <Legend />
                        <Bar dataKey="billed" name="Billed" fill="#0F2942" />
                        <Bar dataKey="collected" name="Collected" fill="#15803D" />
                      </BarChart>
                    </ResponsiveContainer>
                  </Box>
                </CardContent>
              </Card>
            </Grid>
            <Grid size={{ xs: 12, md: 5 }}>
              <Card>
                <CardContent>
                  <Typography variant="subtitle1" gutterBottom>Revenue by Category &amp; Payment Method</Typography>
                  {rev.revenueByCategory.map((c) => (
                    <Box key={c.name} sx={{ display: 'flex', justifyContent: 'space-between', py: 0.5 }}>
                      <Typography variant="body2">{c.name}</Typography>
                      <Typography variant="body2" fontWeight={700}>{formatCurrency(c.amount)}</Typography>
                    </Box>
                  ))}
                  <Typography variant="subtitle2" sx={{ mt: 2, mb: 0.5 }}>Payments by Method</Typography>
                  {rev.paymentsByMethod.map((p) => (
                    <Box key={p.name} sx={{ display: 'flex', justifyContent: 'space-between', py: 0.5 }}>
                      <Typography variant="body2">{p.name}</Typography>
                      <Typography variant="body2" fontWeight={700}>{formatCurrency(p.amount)}</Typography>
                    </Box>
                  ))}
                </CardContent>
              </Card>
            </Grid>
          </Grid>

          {rev.branchComparison.length > 0 && (
            <Card sx={{ mb: 2.5 }}>
              <CardContent>
                <Typography variant="subtitle1" gutterBottom>Branch Performance Comparison</Typography>
                <Table size="small">
                  <TableHead>
                    <TableRow>
                      <TableCell>{t('app.branch')}</TableCell>
                      <TableCell>Job Cards</TableCell>
                      <TableCell>Billed Revenue</TableCell>
                      <TableCell>Collected Cash</TableCell>
                    </TableRow>
                  </TableHead>
                  <TableBody>
                    {rev.branchComparison.map((b) => (
                      <TableRow key={b.branchId}>
                        <TableCell>{b.branchName}</TableCell>
                        <TableCell>{b.jobCards}</TableCell>
                        <TableCell>{formatCurrency(b.billedRevenue)}</TableCell>
                        <TableCell>{formatCurrency(b.collectedCash)}</TableCell>
                      </TableRow>
                    ))}
                  </TableBody>
                </Table>
              </CardContent>
            </Card>
          )}
        </>
      )}

      {perf && (
        <Grid container spacing={2}>
          <Grid size={{ xs: 12, md: 6 }}>
            <Card>
              <CardContent>
                <Typography variant="subtitle1" gutterBottom>Mechanic Productivity (Repeat Vehicles: {perf.repeatCustomerVehicles})</Typography>
                <Table size="small">
                  <TableHead><TableRow><TableCell>Mechanic</TableCell><TableCell>Assigned</TableCell><TableCell>Delivered</TableCell></TableRow></TableHead>
                  <TableBody>
                    {perf.mechanicStats.map((m) => (
                      <TableRow key={m.mechanicName}><TableCell>{m.mechanicName}</TableCell><TableCell>{m.totalAssigned}</TableCell><TableCell>{m.delivered}</TableCell></TableRow>
                    ))}
                  </TableBody>
                </Table>
              </CardContent>
            </Card>
          </Grid>
          <Grid size={{ xs: 12, md: 6 }}>
            <Card>
              <CardContent>
                <Typography variant="subtitle1" gutterBottom>Popular Services</Typography>
                {perf.popularServices.map((s) => (
                  <Box key={s.name} sx={{ display: 'flex', justifyContent: 'space-between', py: 0.5 }}>
                    <Typography variant="body2">{s.name}</Typography>
                    <Typography variant="body2" fontWeight={700}>{s.count}</Typography>
                  </Box>
                ))}
              </CardContent>
            </Card>
          </Grid>
        </Grid>
      )}
    </Box>
  );
};
