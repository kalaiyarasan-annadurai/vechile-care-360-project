import React, { useState } from 'react';
import {
  AppBar,
  Avatar,
  Badge,
  Box,
  BottomNavigation,
  BottomNavigationAction,
  Chip,
  Collapse,
  Divider,
  Drawer,
  IconButton,
  InputAdornment,
  List,
  ListItemButton,
  ListItemIcon,
  ListItemText,
  Menu,
  MenuItem,
  Select,
  TextField,
  Toolbar,
  Tooltip,
  Typography,
  useMediaQuery,
  useTheme,
} from '@mui/material';
import {
  Assessment,
  Build,
  CalendarMonth,
  Category,
  ChevronLeft,
  ChevronRight,
  Close,
  Dashboard,
  DirectionsCar,
  GetApp,
  HelpOutline,
  History,
  Inventory2,
  LocalCarWash,
  Logout,
  MenuBook,
  Menu as MenuIcon,
  Mic,
  Notifications,
  People,
  ReceiptLong,
  RequestQuote,
  Search,
  Settings,
  Translate,
  Wallet,
} from '@mui/icons-material';
import { Outlet, useLocation, useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from '../auth/AuthContext';
import { usePwaInstall } from './InstallAppPrompt';

const DRAWER_WIDTH = 264;
const MINI_WIDTH = 74;

export const AppShell: React.FC = () => {
  const { t, i18n } = useTranslation();
  const theme = useTheme();
  const isMobile = useMediaQuery(theme.breakpoints.down('md'));
  const [mobileOpen, setMobileOpen] = useState(false);
  const [mobileSearchOpen, setMobileSearchOpen] = useState(false);
  const [collapsed, setCollapsed] = useState(false);
  const [quickQuery, setQuickQuery] = useState('');
  const [anchorEl, setAnchorEl] = useState<null | HTMLElement>(null);
  const navigate = useNavigate();
  const location = useLocation();
  const { user, activeBranchId, setActiveBranchId, logout, setLanguage, hasAnyPermission } = useAuth();
  const { canPrompt, triggerInstall } = usePwaInstall();

  const navItems = [
    { label: t('nav.dashboard'), path: '/', icon: <Dashboard />, visible: true },
    { label: t('nav.assistant'), path: '/assistant', icon: <Mic />, visible: true },
    { label: t('nav.vehicles'), path: '/vehicles', icon: <DirectionsCar />, visible: hasAnyPermission('VEHICLE_READ') },
    { label: t('nav.customers'), path: '/customers', icon: <People />, visible: hasAnyPermission('CUSTOMER_READ') },
    { label: t('nav.jobCards'), path: '/job-cards', icon: <Build />, visible: hasAnyPermission('JOBCARD_READ') },
    { label: t('nav.waterWash'), path: '/wash', icon: <LocalCarWash />, visible: hasAnyPermission('WASH_READ') },
    { label: t('nav.estimates'), path: '/estimates', icon: <RequestQuote />, visible: hasAnyPermission('ESTIMATE_MANAGE') },
    { label: t('nav.invoices'), path: '/invoices', icon: <ReceiptLong />, visible: hasAnyPermission('INVOICE_READ', 'PAYMENT_RECORD') },
    { label: t('nav.inventory'), path: '/inventory', icon: <Inventory2 />, visible: hasAnyPermission('INVENTORY_READ') },
    { label: t('nav.expenses'), path: '/expenses', icon: <Wallet />, visible: hasAnyPermission('EXPENSE_READ') },
    { label: t('nav.appointments'), path: '/appointments', icon: <CalendarMonth />, visible: hasAnyPermission('APPOINTMENT_MANAGE') },
    { label: t('nav.reports'), path: '/reports', icon: <Assessment />, visible: hasAnyPermission('REPORT_VIEW_FINANCIAL', 'REPORT_VIEW_OPS') },
    { label: t('nav.catalog'), path: '/catalog', icon: <Category />, visible: hasAnyPermission('CATALOG_MANAGE') },
    { label: t('nav.settings'), path: '/settings', icon: <Settings />, visible: hasAnyPermission('BRANCH_MANAGE', 'EMPLOYEE_MANAGE', 'ORG_MANAGE') },
    { label: t('nav.audit'), path: '/audit', icon: <History />, visible: hasAnyPermission('AUDIT_VIEW') },
    { label: t('nav.tutorial'), path: '/tutorial', icon: <MenuBook />, visible: true },
  ].filter((i) => i.visible);

  const handleSearchSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (quickQuery.trim()) {
      navigate(`/vehicles?q=${encodeURIComponent(quickQuery.trim())}`);
      setMobileSearchOpen(false);
    }
  };

  const activeBranch = user?.branches.find((b) => b.id === activeBranchId) || user?.branches[0];
  const drawerWidth = isMobile ? DRAWER_WIDTH : collapsed ? MINI_WIDTH : DRAWER_WIDTH;

  const drawerContent = (
    <Box
      sx={{
        display: 'flex',
        flexDirection: 'column',
        height: '100%',
        background: 'linear-gradient(180deg, #071222 0%, #0B1F3A 45%, #0F2942 100%)',
        color: '#F8FAFC',
      }}
    >
      <Box
        sx={{
          display: 'flex',
          alignItems: 'center',
          justifyContent: collapsed && !isMobile ? 'center' : 'space-between',
          px: 2,
          py: 2,
          minHeight: 68,
        }}
      >
        {(!collapsed || isMobile) && (
          <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.25 }}>
            <Box component="img" src="/icon.svg" alt="VC360" sx={{ width: 36, height: 36, borderRadius: 2.5 }} />
            <Box>
              <Typography variant="subtitle1" fontWeight={700} sx={{ color: '#FFFFFF', lineHeight: 1.15 }}>
                {t('app.name')}
              </Typography>
              <Typography variant="caption" sx={{ color: '#94A3B8' }}>
                {user?.organizationName}
              </Typography>
            </Box>
          </Box>
        )}
        {!isMobile && (
          <IconButton onClick={() => setCollapsed((c) => !c)} sx={{ color: '#CBD5E1' }} size="small">
            {collapsed ? <ChevronRight /> : <ChevronLeft />}
          </IconButton>
        )}
      </Box>
      <Divider sx={{ borderColor: 'rgba(255,255,255,0.09)' }} />
      <List sx={{ flex: 1, px: 1.25, py: 1.25, overflowY: 'auto' }}>
        {navItems.map((item) => {
          const selected = item.path === '/' ? location.pathname === '/' : location.pathname.startsWith(item.path);
          return (
            <Tooltip key={item.path} title={collapsed && !isMobile ? item.label : ''} placement="right">
              <ListItemButton
                selected={selected}
                onClick={() => {
                  navigate(item.path);
                  if (isMobile) setMobileOpen(false);
                }}
                sx={{
                  borderRadius: 3,
                  mb: 0.5,
                  py: 1,
                  color: selected ? '#FFFFFF' : '#CBD5E1',
                  bgcolor: selected ? 'rgba(56, 189, 248, 0.2)' : 'transparent',
                  '&.Mui-selected': { bgcolor: 'rgba(56, 189, 248, 0.22)' },
                  '&:hover': { bgcolor: 'rgba(255, 255, 255, 0.08)' },
                  justifyContent: collapsed && !isMobile ? 'center' : 'flex-start',
                }}
              >
                <ListItemIcon sx={{ color: selected ? '#38BDF8' : '#94A3B8', minWidth: collapsed && !isMobile ? 0 : 40 }}>
                  {item.icon}
                </ListItemIcon>
                {(!collapsed || isMobile) && (
                  <ListItemText primary={item.label} primaryTypographyProps={{ fontSize: 14, fontWeight: selected ? 600 : 500 }} />
                )}
              </ListItemButton>
            </Tooltip>
          );
        })}
      </List>
      {canPrompt && (
        <Box sx={{ p: 1.5, borderTop: '1px solid rgba(255,255,255,0.09)' }}>
          <ListItemButton
            onClick={() => void triggerInstall()}
            sx={{
              borderRadius: 3,
              bgcolor: 'rgba(56, 189, 248, 0.18)',
              color: '#FFFFFF',
              '&:hover': { bgcolor: 'rgba(56, 189, 248, 0.28)' },
              justifyContent: collapsed && !isMobile ? 'center' : 'flex-start',
            }}
          >
            <ListItemIcon sx={{ color: '#38BDF8', minWidth: collapsed && !isMobile ? 0 : 40 }}>
              <GetApp />
            </ListItemIcon>
            {(!collapsed || isMobile) && (
              <ListItemText primary={t('app.installApp')} primaryTypographyProps={{ fontSize: 14, fontWeight: 600 }} />
            )}
          </ListItemButton>
        </Box>
      )}
    </Box>
  );

  // Active tab normalization for mobile bottom nav
  const bottomValue =
    location.pathname.startsWith('/job-cards')
      ? '/job-cards'
      : location.pathname.startsWith('/assistant')
      ? '/assistant'
      : location.pathname.startsWith('/wash')
      ? '/wash'
      : location.pathname.startsWith('/invoices')
      ? '/invoices'
      : location.pathname.startsWith('/vehicles')
      ? '/vehicles'
      : '/';

  return (
    <Box sx={{ display: 'flex', minHeight: '100dvh', bgcolor: 'background.default', overflowX: 'hidden' }}>
      {!isMobile ? (
        <Drawer
          variant="permanent"
          sx={{
            width: drawerWidth,
            flexShrink: 0,
            '& .MuiDrawer-paper': { width: drawerWidth, boxSizing: 'border-box', borderRight: 'none' },
          }}
        >
          {drawerContent}
        </Drawer>
      ) : (
        <Drawer
          variant="temporary"
          open={mobileOpen}
          onClose={() => setMobileOpen(false)}
          ModalProps={{ keepMounted: true }}
          sx={{ '& .MuiDrawer-paper': { width: DRAWER_WIDTH, border: 'none' } }}
        >
          {drawerContent}
        </Drawer>
      )}

      <Box sx={{ flex: 1, display: 'flex', flexDirection: 'column', minWidth: 0, pb: isMobile ? 10 : 0 }}>
        <AppBar
          position="sticky"
          color="inherit"
          elevation={0}
          sx={{
            borderBottom: '1px solid rgba(15, 23, 42, 0.08)',
            bgcolor: 'rgba(255, 255, 255, 0.92)',
            backdropFilter: 'blur(12px)',
            pt: 'env(safe-area-inset-top)',
          }}
        >
          <Toolbar sx={{ gap: 1, minHeight: { xs: 60, sm: 64 }, px: { xs: 1.5, sm: 2.5 } }}>
            {isMobile && (
              <>
                <IconButton edge="start" onClick={() => setMobileOpen(true)} aria-label="menu" size="small">
                  <MenuIcon />
                </IconButton>
                <Box
                  onClick={() => navigate('/')}
                  sx={{ display: 'flex', alignItems: 'center', gap: 1, cursor: 'pointer', minWidth: 0 }}
                >
                  <Box component="img" src="/icon.svg" alt="VC360" sx={{ width: 30, height: 30, borderRadius: 2 }} />
                  <Box sx={{ minWidth: 0 }}>
                    <Typography variant="subtitle2" fontWeight={700} noWrap sx={{ lineHeight: 1.1 }}>
                      {t('app.name')}
                    </Typography>
                    {activeBranch && (
                      <Typography variant="caption" color="text.secondary" noWrap display="block" sx={{ fontSize: 10 }}>
                        {activeBranch.name}
                      </Typography>
                    )}
                  </Box>
                </Box>
              </>
            )}

            {!isMobile && (
              <Box component="form" onSubmit={handleSearchSubmit} sx={{ flex: 1, maxWidth: 440 }}>
                <TextField
                  size="small"
                  fullWidth
                  placeholder={t('app.searchPlaceholder')}
                  value={quickQuery}
                  onChange={(e) => setQuickQuery(e.target.value)}
                  InputProps={{
                    sx: { borderRadius: 999, bgcolor: '#F8FAFC' },
                    startAdornment: (
                      <InputAdornment position="start">
                        <Search fontSize="small" color="action" />
                      </InputAdornment>
                    ),
                  }}
                />
              </Box>
            )}

            <Box sx={{ display: 'flex', alignItems: 'center', gap: 0.75, ml: 'auto' }}>
              {isMobile && (
                <IconButton
                  size="small"
                  onClick={() => setMobileSearchOpen((v) => !v)}
                  aria-label={t('app.search')}
                  sx={{ bgcolor: mobileSearchOpen ? 'action.selected' : '#F1F5F9' }}
                >
                  {mobileSearchOpen ? <Close fontSize="small" /> : <Search fontSize="small" />}
                </IconButton>
              )}

              {!isMobile && user && user.branches.length > 0 && (
                <Select
                  size="small"
                  value={activeBranchId}
                  onChange={(e) => setActiveBranchId(e.target.value)}
                  sx={{ minWidth: 165, fontSize: 13, borderRadius: 999 }}
                  aria-label={t('app.branch')}
                >
                  {user.branches.map((b) => (
                    <MenuItem key={b.id} value={b.id}>
                      {b.name}
                    </MenuItem>
                  ))}
                </Select>
              )}

              <Select
                size="small"
                value={i18n.language === 'ta' ? 'ta' : 'en'}
                onChange={(e) => setLanguage(e.target.value as 'en' | 'ta')}
                startAdornment={!isMobile ? <Translate fontSize="small" sx={{ mr: 0.5, color: 'text.secondary' }} /> : undefined}
                sx={{ fontSize: 12, borderRadius: 999, '& .MuiSelect-select': { py: 0.75, px: 1.25 } }}
                inputProps={{ 'aria-label': t('app.language') }}
              >
                <MenuItem value="en">EN</MenuItem>
                <MenuItem value="ta">தமிழ்</MenuItem>
              </Select>

              {!isMobile && (
                <Tooltip title={t('nav.assistant')}>
                  <IconButton
                    onClick={() => navigate('/assistant')}
                    size="small"
                    color="secondary"
                    aria-label={t('nav.assistant')}
                    sx={{ bgcolor: 'rgba(2, 132, 199, 0.1)' }}
                  >
                    <Mic fontSize="small" />
                  </IconButton>
                </Tooltip>
              )}

              {canPrompt && (
                <Tooltip title={t('app.installApp')}>
                  <IconButton
                    onClick={() => void triggerInstall()}
                    size="small"
                    color="secondary"
                    aria-label={t('app.installApp')}
                    sx={{ bgcolor: 'rgba(2, 132, 199, 0.1)' }}
                  >
                    <GetApp fontSize="small" />
                  </IconButton>
                </Tooltip>
              )}

              <Tooltip title={t('nav.tutorial')}>
                <IconButton
                  onClick={() => navigate('/tutorial')}
                  size="small"
                  aria-label={t('nav.tutorial')}
                  sx={{ bgcolor: '#F1F5F9' }}
                >
                  <HelpOutline fontSize="small" />
                </IconButton>
              </Tooltip>

              {!isMobile && (
                <IconButton onClick={() => navigate('/')} size="small" aria-label="notifications">
                  <Badge color="secondary" variant="dot" invisible>
                    <Notifications fontSize="small" />
                  </Badge>
                </IconButton>
              )}

              <IconButton onClick={(e) => setAnchorEl(e.currentTarget)} size="small">
                <Avatar
                  sx={{
                    width: 34,
                    height: 34,
                    background: 'linear-gradient(135deg, #0B1F3A 0%, #0284C7 100%)',
                    fontSize: 14,
                    fontWeight: 700,
                  }}
                >
                  {user?.fullName?.charAt(0) || 'U'}
                </Avatar>
              </IconButton>
              <Menu anchorEl={anchorEl} open={Boolean(anchorEl)} onClose={() => setAnchorEl(null)}>
                <Box sx={{ px: 2, py: 1 }}>
                  <Typography variant="subtitle2">{user?.fullName}</Typography>
                  <Typography variant="caption" color="text.secondary">{user?.email}</Typography>
                  <Box sx={{ mt: 0.75, display: 'flex', gap: 0.5, flexWrap: 'wrap' }}>
                    {user?.roles.map((r) => (
                      <Chip key={r} label={r} size="small" color="primary" variant="outlined" />
                    ))}
                  </Box>
                  {user && user.branches.length > 1 && (
                    <Select
                      size="small"
                      fullWidth
                      value={activeBranchId}
                      onChange={(e) => {
                        setActiveBranchId(e.target.value);
                        setAnchorEl(null);
                      }}
                      sx={{ mt: 1.5, fontSize: 13 }}
                    >
                      {user.branches.map((b) => (
                        <MenuItem key={b.id} value={b.id}>{b.name}</MenuItem>
                      ))}
                    </Select>
                  )}
                </Box>
                <Divider />
                <MenuItem
                  onClick={async () => {
                    setAnchorEl(null);
                    await logout();
                    navigate('/login');
                  }}
                >
                  <ListItemIcon><Logout fontSize="small" /></ListItemIcon>
                  {t('app.logout')}
                </MenuItem>
              </Menu>
            </Box>
          </Toolbar>

          {isMobile && (
            <Collapse in={mobileSearchOpen}>
              <Box component="form" onSubmit={handleSearchSubmit} sx={{ px: 1.5, pb: 1.25 }}>
                <TextField
                  size="small"
                  fullWidth
                  autoFocus
                  placeholder={t('app.searchPlaceholder')}
                  value={quickQuery}
                  onChange={(e) => setQuickQuery(e.target.value)}
                  InputProps={{
                    sx: { borderRadius: 999, bgcolor: '#F8FAFC' },
                    startAdornment: (
                      <InputAdornment position="start">
                        <Search fontSize="small" color="action" />
                      </InputAdornment>
                    ),
                  }}
                />
              </Box>
            </Collapse>
          )}
        </AppBar>

        <Box component="main" sx={{ flex: 1, p: { xs: 1.5, sm: 2.5, md: 3 }, maxWidth: 1440, width: '100%', mx: 'auto' }}>
          <Outlet />
        </Box>
      </Box>

      {isMobile && (
        <BottomNavigation
          value={bottomValue}
          onChange={(_, val) => navigate(val)}
          showLabels
          sx={{
            position: 'fixed',
            bottom: 0,
            left: 0,
            right: 0,
            height: 'auto',
            minHeight: 64,
            pb: 'env(safe-area-inset-bottom)',
            bgcolor: 'rgba(255, 255, 255, 0.94)',
            backdropFilter: 'blur(16px)',
            borderTop: '1px solid rgba(15, 23, 42, 0.08)',
            boxShadow: '0 -6px 24px rgba(11, 31, 58, 0.06)',
            zIndex: 1100,
            '& .MuiBottomNavigationAction-root': {
              minWidth: 0,
              py: 0.75,
              px: 0.5,
              color: 'text.secondary',
              '&.Mui-selected': {
                color: 'secondary.main',
              },
            },
            '& .MuiBottomNavigationAction-label': {
              fontSize: 11,
              fontWeight: 600,
              mt: 0.25,
            },
          }}
        >
          <BottomNavigationAction label={t('nav.dashboard')} value="/" icon={<Dashboard />} />
          {hasAnyPermission('JOBCARD_READ') && (
            <BottomNavigationAction label={t('nav.jobCards')} value="/job-cards" icon={<Build />} />
          )}
          <BottomNavigationAction
            label="AI"
            value="/assistant"
            icon={
              <Box
                sx={{
                  width: 34,
                  height: 34,
                  borderRadius: '50%',
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'center',
                  background: 'linear-gradient(135deg, #0B1F3A 0%, #0284C7 100%)',
                  color: '#FFFFFF',
                  boxShadow: '0 4px 12px rgba(2, 132, 199, 0.35)',
                }}
              >
                <Mic sx={{ fontSize: 19 }} />
              </Box>
            }
          />
          {hasAnyPermission('WASH_READ') && (
            <BottomNavigationAction label={t('nav.waterWash')} value="/wash" icon={<LocalCarWash />} />
          )}
          {hasAnyPermission('INVOICE_READ', 'PAYMENT_RECORD') ? (
            <BottomNavigationAction label={t('nav.invoices')} value="/invoices" icon={<ReceiptLong />} />
          ) : (
            hasAnyPermission('VEHICLE_READ') && (
              <BottomNavigationAction label={t('nav.vehicles')} value="/vehicles" icon={<DirectionsCar />} />
            )
          )}
        </BottomNavigation>
      )}
    </Box>
  );
};
