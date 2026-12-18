import React, { useMemo, useState } from 'react';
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
  Grid2 as Grid,
  InputAdornment,
  LinearProgress,
  Stack,
  Tab,
  Tabs,
  TextField,
  Typography,
  useMediaQuery,
  useTheme,
} from '@mui/material';
import {
  Android,
  CheckCircle,
  CheckCircleOutline,
  MenuBook,
  OpenInNew,
  Print,
  Search,
  ZoomIn,
} from '@mui/icons-material';
import { useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from '../auth/AuthContext';
import { isCapacitorNative } from '../components/InstallAppPrompt';

type RoleFilter = 'ALL' | 'RECEPTIONIST' | 'MECHANIC' | 'WASHER' | 'CASHIER' | 'MANAGER';

interface LessonConfig {
  key: string;
  roles: Exclude<RoleFilter, 'ALL'>[];
  screenshot: string;
  route: string;
  requiredPerms?: string[];
}

const LESSONS: LessonConfig[] = [
  {
    key: 'gettingStarted',
    roles: ['RECEPTIONIST', 'MECHANIC', 'WASHER', 'CASHIER', 'MANAGER'],
    screenshot: '/guide/01-login-mobile.png',
    route: '/',
  },
  {
    key: 'navigation',
    roles: ['RECEPTIONIST', 'MECHANIC', 'WASHER', 'CASHIER', 'MANAGER'],
    screenshot: '/guide/03-mobile-menu.png',
    route: '/',
  },
  {
    key: 'vehicleHistory',
    roles: ['RECEPTIONIST', 'MECHANIC', 'MANAGER'],
    screenshot: '/guide/04-vehicles-history.png',
    route: '/vehicles',
    requiredPerms: ['VEHICLE_READ'],
  },
  {
    key: 'jobCardIntake',
    roles: ['RECEPTIONIST', 'MANAGER'],
    screenshot: '/guide/05-jobcard-create.png',
    route: '/job-cards',
    requiredPerms: ['JOBCARD_READ'],
  },
  {
    key: 'linkLater',
    roles: ['RECEPTIONIST', 'MANAGER'],
    screenshot: '/guide/06-jobcard-detail.png',
    route: '/job-cards',
    requiredPerms: ['JOBCARD_READ'],
  },
  {
    key: 'mechanicWorkflow',
    roles: ['MECHANIC', 'MANAGER'],
    screenshot: '/guide/06-jobcard-detail.png',
    route: '/job-cards',
    requiredPerms: ['JOBCARD_READ'],
  },
  {
    key: 'waterWash',
    roles: ['WASHER', 'RECEPTIONIST', 'MANAGER'],
    screenshot: '/guide/07-water-wash.png',
    route: '/wash',
    requiredPerms: ['WASH_READ'],
  },
  {
    key: 'billingWhatsapp',
    roles: ['CASHIER', 'RECEPTIONIST', 'MANAGER'],
    screenshot: '/guide/08-billing-invoice.png',
    route: '/invoices',
    requiredPerms: ['INVOICE_READ', 'PAYMENT_RECORD'],
  },
  {
    key: 'managerInventory',
    roles: ['MANAGER'],
    screenshot: '/guide/02-dashboard-mobile.png',
    route: '/inventory',
    requiredPerms: ['INVENTORY_READ'],
  },
  {
    key: 'aiAssistant',
    roles: ['RECEPTIONIST', 'MECHANIC', 'WASHER', 'CASHIER', 'MANAGER'],
    screenshot: '/guide/10-assistant-mobile.png',
    route: '/assistant',
  },
];

const ROLE_TABS: RoleFilter[] = ['ALL', 'RECEPTIONIST', 'MECHANIC', 'WASHER', 'CASHIER', 'MANAGER'];

export const TutorialPage: React.FC = () => {
  const { t } = useTranslation();
  const { user, hasAnyPermission } = useAuth();
  const navigate = useNavigate();
  const theme = useTheme();
  const isMobile = useMediaQuery(theme.breakpoints.down('md'));

  const storageKey = `vc360_tutorial_done_${user?.id || 'staff'}`;
  const [completedKeys, setCompletedKeys] = useState<string[]>(() => {
    try {
      const saved = localStorage.getItem(storageKey);
      return saved ? (JSON.parse(saved) as string[]) : [];
    } catch {
      return [];
    }
  });

  const [roleFilter, setRoleFilter] = useState<RoleFilter>('ALL');
  const [searchQuery, setSearchQuery] = useState('');
  const [zoomed, setZoomed] = useState<{ src: string; title: string } | null>(null);

  const toggleLessonDone = (lessonKey: string) => {
    setCompletedKeys((prev) => {
      const next = prev.includes(lessonKey)
        ? prev.filter((k) => k !== lessonKey)
        : [...prev, lessonKey];
      try {
        localStorage.setItem(storageKey, JSON.stringify(next));
      } catch {
        // Ignore storage quota errors
      }
      return next;
    });
  };

  const resetProgress = () => {
    setCompletedKeys([]);
    try {
      localStorage.removeItem(storageKey);
    } catch {
      // Ignore storage errors
    }
  };

  const lessonItems = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    return LESSONS.map((cfg) => {
      const title = t(`tutorial.lessons.${cfg.key}.title`);
      const summary = t(`tutorial.lessons.${cfg.key}.summary`);
      const stepsRaw = t(`tutorial.lessons.${cfg.key}.steps`, { returnObjects: true });
      const steps = Array.isArray(stepsRaw) ? (stepsRaw as string[]) : [];
      const tip = t(`tutorial.lessons.${cfg.key}.tip`);
      return { ...cfg, title, summary, steps, tip };
    }).filter((item) => {
      if (roleFilter !== 'ALL' && !item.roles.includes(roleFilter)) {
        return false;
      }
      if (!q) return true;
      const haystack = `${item.title} ${item.summary} ${item.tip} ${item.steps.join(' ')}`.toLowerCase();
      return haystack.includes(q);
    });
  }, [roleFilter, searchQuery, t]);

  const totalCount = LESSONS.length;
  const doneCount = completedKeys.filter((k) => LESSONS.some((l) => l.key === k)).length;
  const progressPct = totalCount > 0 ? Math.round((doneCount / totalCount) * 100) : 0;

  return (
    <Box>
      {/* Header */}
      <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', mb: 2, flexWrap: 'wrap', gap: 1.5 }}>
        <Box>
          <Stack direction="row" spacing={1} alignItems="center">
            <MenuBook color="primary" />
            <Typography variant="h5" fontWeight={700}>{t('tutorial.title')}</Typography>
          </Stack>
          <Typography variant="body2" color="text.secondary" sx={{ mt: 0.5 }}>
            {t('tutorial.subtitle')}
          </Typography>
        </Box>
        <Stack direction="row" spacing={1} flexWrap="wrap">
          {doneCount > 0 && (
            <Button size="small" variant="text" onClick={resetProgress}>
              {t('tutorial.resetProgress')}
            </Button>
          )}
          {!isCapacitorNative() && (
            <Button
              component="a"
              href="/downloads/VehicleCare360.apk"
              download="VehicleCare360.apk"
              variant="outlined"
              size="small"
              startIcon={<Android />}
            >
              {t('app.downloadApk')}
            </Button>
          )}
          <Button variant="outlined" size="small" startIcon={<Print />} onClick={() => window.print()}>
            {t('tutorial.printGuide')}
          </Button>
        </Stack>
      </Box>

      {/* Progress & Filters */}
      <Card sx={{ mb: 2.5 }}>
        <CardContent>
          <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 1, flexWrap: 'wrap', gap: 1 }}>
            <Typography variant="subtitle2" fontWeight={700}>{t('tutorial.progressLabel')}</Typography>
            <Chip
              size="small"
              color={doneCount === totalCount ? 'success' : 'primary'}
              label={t('tutorial.completedCount', { done: doneCount, total: totalCount })}
            />
          </Box>
          <LinearProgress variant="determinate" value={progressPct} sx={{ height: 8, borderRadius: 4, mb: 2 }} />

          <Grid container spacing={1.5} alignItems="center">
            <Grid size={{ xs: 12, md: 5 }}>
              <TextField
                fullWidth
                size="small"
                placeholder={t('tutorial.searchPlaceholder')}
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.target.value)}
                InputProps={{
                  startAdornment: (
                    <InputAdornment position="start">
                      <Search fontSize="small" />
                    </InputAdornment>
                  ),
                }}
              />
            </Grid>
            <Grid size={{ xs: 12, md: 7 }}>
              <Tabs
                value={roleFilter}
                onChange={(_, val: RoleFilter) => setRoleFilter(val)}
                variant="scrollable"
                scrollButtons="auto"
              >
                {ROLE_TABS.map((r) => (
                  <Tab key={r} value={r} label={t(`tutorial.roles.${r}`)} sx={{ minHeight: 40, py: 0.5 }} />
                ))}
              </Tabs>
            </Grid>
          </Grid>
        </CardContent>
      </Card>

      {/* Lessons List */}
      {lessonItems.length === 0 ? (
        <Alert severity="info">{t('app.noData')}</Alert>
      ) : (
        <Stack spacing={2.5}>
          {lessonItems.map((lesson) => {
            const isDone = completedKeys.includes(lesson.key);
            const canOpenRoute = !lesson.requiredPerms || hasAnyPermission(...lesson.requiredPerms);

            return (
              <Card key={lesson.key} variant="outlined" sx={{ borderColor: isDone ? 'success.light' : 'divider' }}>
                <CardContent>
                  <Grid container spacing={2.5} alignItems="flex-start">
                    {/* Mobile Screenshot Frame */}
                    <Grid size={{ xs: 12, sm: 4, md: 3 }}>
                      <Box
                        onClick={() => setZoomed({ src: lesson.screenshot, title: lesson.title })}
                        role="button"
                        tabIndex={0}
                        onKeyDown={(e) => e.key === 'Enter' && setZoomed({ src: lesson.screenshot, title: lesson.title })}
                        sx={{
                          mx: 'auto',
                          maxWidth: 210,
                          borderRadius: 3,
                          border: '6px solid #0F172A',
                          bgcolor: '#0F172A',
                          overflow: 'hidden',
                          cursor: 'pointer',
                          boxShadow: 3,
                          position: 'relative',
                          '&:hover .zoom-hint': { opacity: 1 },
                        }}
                      >
                        <Box
                          component="img"
                          src={lesson.screenshot}
                          alt={lesson.title}
                          loading="lazy"
                          sx={{ width: '100%', display: 'block', bgcolor: '#F8FAFC' }}
                        />
                        <Box
                          className="zoom-hint"
                          sx={{
                            py: 0.5,
                            px: 1,
                            bgcolor: 'rgba(15, 23, 42, 0.88)',
                            color: '#FFFFFF',
                            display: 'flex',
                            alignItems: 'center',
                            justifyContent: 'center',
                            gap: 0.5,
                          }}
                        >
                          <ZoomIn sx={{ fontSize: 15 }} />
                          <Typography variant="caption">{t('tutorial.tapToZoom')}</Typography>
                        </Box>
                      </Box>
                    </Grid>

                    {/* Lesson Instructions */}
                    <Grid size={{ xs: 12, sm: 8, md: 9 }}>
                      <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', flexWrap: 'wrap', gap: 1, mb: 1 }}>
                        <Typography variant="h6" fontWeight={700}>{lesson.title}</Typography>
                        <Stack direction="row" spacing={0.5} flexWrap="wrap" gap={0.5}>
                          {lesson.roles.slice(0, 3).map((r) => (
                            <Chip key={r} label={t(`tutorial.roles.${r}`)} size="small" variant="outlined" color="primary" />
                          ))}
                          {isDone && (
                            <Chip icon={<CheckCircle />} label={t('tutorial.completedBadge')} size="small" color="success" />
                          )}
                        </Stack>
                      </Box>

                      <Typography variant="body2" color="text.secondary" sx={{ mb: 1.5 }}>
                        {lesson.summary}
                      </Typography>

                      <Stack component="ol" spacing={1} sx={{ pl: 2.5, my: 0, mb: 2 }}>
                        {lesson.steps.map((step, idx) => (
                          <Typography key={idx} component="li" variant="body2">
                            {step}
                          </Typography>
                        ))}
                      </Stack>

                      <Alert severity="info" sx={{ mb: 2 }}>
                        <strong>{t('tutorial.tipLabel')}:</strong> {lesson.tip}
                      </Alert>

                      <Divider sx={{ mb: 1.5 }} />

                      <Stack direction="row" spacing={1.5} flexWrap="wrap" gap={1}>
                        <Button
                          size="small"
                          variant={isDone ? 'contained' : 'outlined'}
                          color={isDone ? 'success' : 'primary'}
                          startIcon={isDone ? <CheckCircle /> : <CheckCircleOutline />}
                          onClick={() => toggleLessonDone(lesson.key)}
                        >
                          {isDone ? t('tutorial.completedBadge') : t('tutorial.markDone')}
                        </Button>
                        {canOpenRoute && (
                          <Button
                            size="small"
                            variant="contained"
                            endIcon={<OpenInNew />}
                            onClick={() => navigate(lesson.route)}
                          >
                            {t('tutorial.openScreen')}
                          </Button>
                        )}
                      </Stack>
                    </Grid>
                  </Grid>
                </CardContent>
              </Card>
            );
          })}
        </Stack>
      )}

      {/* Fullscreen / Lightbox Screenshot Modal */}
      <Dialog open={Boolean(zoomed)} onClose={() => setZoomed(null)} maxWidth="sm" fullWidth fullScreen={isMobile}>
        <DialogTitle>{zoomed?.title}</DialogTitle>
        <DialogContent dividers sx={{ display: 'flex', justifyContent: 'center', bgcolor: '#0F172A' }}>
          {zoomed && (
            <Box
              component="img"
              src={zoomed.src}
              alt={zoomed.title}
              sx={{ maxWidth: '100%', maxHeight: isMobile ? '82vh' : '75vh', borderRadius: 2, objectFit: 'contain' }}
            />
          )}
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setZoomed(null)}>{t('app.close')}</Button>
        </DialogActions>
      </Dialog>
    </Box>
  );
};
