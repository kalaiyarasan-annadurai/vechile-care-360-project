import React, { useState } from 'react';
import {
  AppBar,
  Avatar,
  Badge,
  Box,
  BottomNavigation,
  BottomNavigationAction,
  Chip,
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
  ChevronLeft,
  ChevronRight,
  Dashboard,
  DirectionsCar,
  History,
  HelpOutline,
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
  Category,
} from '@mui/icons-material';
import { Outlet, useLocation, useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from '../auth/AuthContext';

const DRAWER_WIDTH = 256;
const MINI_WIDTH = 72;

export const AppShell: React.FC = () => {
  const { t, i18n } = useTranslation();
  const theme = useTheme();
  const isMobile = useMediaQuery(theme.breakpoints.down('md'));
  const [mobileOpen, setMobileOpen] = useState(false);
  const [collapsed, setCollapsed] = useState(false);
  const [quickQuery, setQuickQuery] = useState('');
  const [anchorEl, setAnchorEl] = useState<null | HTMLElement>(null);
  const navigate = useNavigate();
  const location = useLocation();
  const { user, activeBranchId, setActiveBranchId, logout, setLanguage, hasAnyPermission } = useAuth();

  const navItems = [
    { label: t('nav.dashboard'), path: '/', icon: <Dashboard />, visible: true },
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
    { label: t('nav.assistant'), path: '/assistant', icon: <Mic />, visible: true },
  ].filter((i) => i.visible);

  const handleSearchSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (quickQuery.trim()) {
      navigate(`/vehicles?q=${encodeURIComponent(quickQuery.trim())}`);
    }
  };

  const drawerWidth = isMobile ? DRAWER_WIDTH : collapsed ? MINI_WIDTH : DRAWER_WIDTH;

  const drawerContent = (
    <Box sx={{ display: 'flex', flexDirection: 'column', height: '100%', bgcolor: '#0F2942', color: '#F8FAFC' }}>
      <Box sx={{ display: 'flex', alignItems: 'center', justifyContent: collapsed && !isMobile ? 'center' : 'space-between', px: 2, py: 2, minHeight: 64 }}>
        {(!collapsed || isMobile) && (
          <Box>
            <Typography variant="subtitle1" fontWeight={700} sx={{ color: '#FFFFFF', lineHeight: 1.2 }}>
              {t('app.name')}
            </Typography>
            <Typography variant="caption" sx={{ color: '#94A3B8' }}>
              {user?.organizationName}
            </Typography>
          </Box>
        )}
        {!isMobile && (
          <IconButton onClick={() => setCollapsed((c) => !c)} sx={{ color: '#CBD5E1' }} size="small">
            {collapsed ? <ChevronRight /> : <ChevronLeft />}
          </IconButton>
        )}
      </Box>
      <Divider sx={{ borderColor: 'rgba(255,255,255,0.1)' }} />
      <List sx={{ flex: 1, px: 1, py: 1, overflowY: 'auto' }}>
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
                  borderRadius: 2,
                  mb: 0.5,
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
    </Box>
  );

  return (
    <Box sx={{ display: 'flex', minHeight: '100vh', bgcolor: 'background.default', overflowX: 'hidden' }}>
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
          sx={{ '& .MuiDrawer-paper': { width: DRAWER_WIDTH } }}
        >
          {drawerContent}
        </Drawer>
      )}

      <Box sx={{ flex: 1, display: 'flex', flexDirection: 'column', minWidth: 0, pb: isMobile ? 8 : 0 }}>
        <AppBar position="sticky" color="inherit" elevation={0} sx={{ borderBottom: '1px solid #E2E8F0', bgcolor: '#FFFFFF' }}>
          <Toolbar sx={{ gap: 1.5, flexWrap: 'wrap', py: 0.75 }}>
            {isMobile && (
              <IconButton edge="start" onClick={() => setMobileOpen(true)} aria-label="menu">
                <MenuIcon />
              </IconButton>
            )}

            <Box component="form" onSubmit={handleSearchSubmit} sx={{ flex: 1, minWidth: { xs: 160, sm: 260 }, maxWidth: 440 }}>
              <TextField
                size="small"
                fullWidth
                placeholder={t('app.searchPlaceholder')}
                value={quickQuery}
                onChange={(e) => setQuickQuery(e.target.value)}
                InputProps={{
                  startAdornment: (
                    <InputAdornment position="start">
                      <Search fontSize="small" color="action" />
                    </InputAdornment>
                  ),
                }}
              />
            </Box>

            <Box sx={{ display: 'flex', alignItems: 'center', gap: 1, ml: 'auto' }}>
              {user && user.branches.length > 0 && (
                <Select
                  size="small"
                  value={activeBranchId}
                  onChange={(e) => setActiveBranchId(e.target.value)}
                  sx={{ minWidth: { xs: 120, sm: 170 }, fontSize: 13 }}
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
                startAdornment={<Translate fontSize="small" sx={{ mr: 0.5, color: 'text.secondary' }} />}
                sx={{ fontSize: 13 }}
                inputProps={{ 'aria-label': t('app.language') }}
              >
                <MenuItem value="en">EN</MenuItem>
                <MenuItem value="ta">தமிழ்</MenuItem>
              </Select>

              <Tooltip title={t('nav.assistant')}>
                <IconButton onClick={() => navigate('/assistant')} size="small" color="primary" aria-label={t('nav.assistant')}>
                  <Mic fontSize="small" />
                </IconButton>
              </Tooltip>

              <Tooltip title={t('nav.tutorial')}>
                <IconButton onClick={() => navigate('/tutorial')} size="small" aria-label={t('nav.tutorial')}>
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
                <Avatar sx={{ width: 32, height: 32, bgcolor: 'primary.main', fontSize: 14 }}>
                  {user?.fullName?.charAt(0) || 'U'}
                </Avatar>
              </IconButton>
              <Menu anchorEl={anchorEl} open={Boolean(anchorEl)} onClose={() => setAnchorEl(null)}>
                <Box sx={{ px: 2, py: 1 }}>
                  <Typography variant="subtitle2">{user?.fullName}</Typography>
                  <Typography variant="caption" color="text.secondary">{user?.email}</Typography>
                  <Box sx={{ mt: 0.5, display: 'flex', gap: 0.5, flexWrap: 'wrap' }}>
                    {user?.roles.map((r) => (
                      <Chip key={r} label={r} size="small" color="primary" variant="outlined" />
                    ))}
                  </Box>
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
        </AppBar>

        <Box component="main" sx={{ flex: 1, p: { xs: 1.5, sm: 2.5, md: 3 }, maxWidth: 1440, width: '100%', mx: 'auto' }}>
          <Outlet />
        </Box>
      </Box>

      {isMobile && (
        <BottomNavigation
          value={location.pathname}
          onChange={(_, val) => navigate(val)}
          showLabels
          sx={{
            position: 'fixed',
            bottom: 0,
            left: 0,
            right: 0,
            borderTop: '1px solid #E2E8F0',
            zIndex: 1100,
          }}
        >
          <BottomNavigationAction label={t('nav.dashboard')} value="/" icon={<Dashboard />} />
          {hasAnyPermission('JOBCARD_READ') && (
            <BottomNavigationAction label={t('nav.jobCards')} value="/job-cards" icon={<Build />} />
          )}
          {hasAnyPermission('WASH_READ') && (
            <BottomNavigationAction label={t('nav.waterWash')} value="/wash" icon={<LocalCarWash />} />
          )}
          {hasAnyPermission('VEHICLE_READ') && (
            <BottomNavigationAction label={t('nav.vehicles')} value="/vehicles" icon={<DirectionsCar />} />
          )}
          {hasAnyPermission('INVOICE_READ', 'PAYMENT_RECORD') && (
            <BottomNavigationAction label={t('nav.invoices')} value="/invoices" icon={<ReceiptLong />} />
          )}
        </BottomNavigation>
      )}
    </Box>
  );
};
