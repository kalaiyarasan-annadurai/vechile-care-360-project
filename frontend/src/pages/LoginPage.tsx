import React, { useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  MenuItem,
  Select,
  Stack,
  TextField,
  Typography,
} from '@mui/material';
import { Android, Translate } from '@mui/icons-material';
import { useForm } from 'react-hook-form';
import { z } from 'zod';
import { zodResolver } from '@hookform/resolvers/zod';
import { useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from '../auth/AuthContext';
import { extractErrorMessage } from '../api/client';
import { InstallAppBanner, isCapacitorNative } from '../components/InstallAppPrompt';

const DEV_ACCOUNTS = [
  { role: 'OWNER', email: 'owner@vehiclecare360.local' },
  { role: 'MANAGER', email: 'manager@vehiclecare360.local' },
  { role: 'RECEPTIONIST', email: 'reception@vehiclecare360.local' },
  { role: 'MECHANIC', email: 'mechanic@vehiclecare360.local' },
  { role: 'CASHIER', email: 'cashier@vehiclecare360.local' },
  { role: 'WASHER', email: 'washer@vehiclecare360.local' },
];

export const LoginPage: React.FC = () => {
  const { t, i18n } = useTranslation();
  const { login, setLanguage } = useAuth();
  const navigate = useNavigate();
  const [errorMsg, setErrorMsg] = useState('');

  const schema = z.object({
    email: z.string().email(t('validation.invalidEmail')),
    password: z.string().min(1, t('validation.required')),
  });

  type FormValues = z.infer<typeof schema>;

  const {
    register,
    handleSubmit,
    setValue,
    formState: { errors, isSubmitting },
  } = useForm<FormValues>({
    resolver: zodResolver(schema),
    defaultValues: { email: '', password: '' },
  });

  const onSubmit = async (values: FormValues) => {
    setErrorMsg('');
    try {
      await login(values.email, values.password);
      navigate('/', { replace: true });
    } catch (err) {
      setErrorMsg(extractErrorMessage(err, t('auth.invalidCredentials')));
    }
  };

  return (
    <Box
      sx={{
        minHeight: '100dvh',
        display: 'flex',
        flexDirection: 'column',
        alignItems: 'center',
        justifyContent: 'center',
        background: 'radial-gradient(circle at 80% 10%, rgba(56, 189, 248, 0.22) 0%, transparent 40%), linear-gradient(155deg, #071222 0%, #0B1F3A 55%, #174578 100%)',
        p: 2,
      }}
    >
      <Card
        sx={{
          maxWidth: 430,
          width: '100%',
          p: { xs: 1, sm: 1.5 },
          borderRadius: 5,
          boxShadow: '0 24px 64px rgba(0, 0, 0, 0.35)',
          border: '1px solid rgba(255,255,255,0.18)',
        }}
      >
        <CardContent>
          <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 3 }}>
            <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.5 }}>
              <Box
                component="img"
                src="/icon.svg"
                alt="VehicleCare 360"
                sx={{ width: 46, height: 46, borderRadius: 3, boxShadow: 2 }}
              />
              <Box>
                <Typography variant="h6" color="primary.main" sx={{ lineHeight: 1.2 }}>
                  {t('app.name')}
                </Typography>
                <Typography variant="caption" color="text.secondary">
                  {t('app.tagline')}
                </Typography>
              </Box>
            </Box>
            <Select
              size="small"
              value={i18n.language === 'ta' ? 'ta' : 'en'}
              onChange={(e) => setLanguage(e.target.value as 'en' | 'ta')}
              startAdornment={<Translate fontSize="small" sx={{ mr: 0.5, color: 'secondary.main' }} />}
              sx={{ borderRadius: 999, bgcolor: '#F8FAFC', fontSize: 13 }}
            >
              <MenuItem value="en">EN</MenuItem>
              <MenuItem value="ta">தமிழ்</MenuItem>
            </Select>
          </Box>

          <Typography variant="h5" gutterBottom>
            {t('auth.title')}
          </Typography>
          <Typography variant="body2" color="text.secondary" sx={{ mb: 3 }}>
            {t('auth.subtitle')}
          </Typography>

          {errorMsg && (
            <Alert severity="error" sx={{ mb: 2, borderRadius: 3 }}>
              {errorMsg}
            </Alert>
          )}

          <Stack component="form" onSubmit={handleSubmit(onSubmit)} spacing={2}>
            <TextField
              label={t('auth.email')}
              type="email"
              fullWidth
              {...register('email')}
              error={Boolean(errors.email)}
              helperText={errors.email?.message}
            />
            <TextField
              label={t('auth.password')}
              type="password"
              fullWidth
              {...register('password')}
              error={Boolean(errors.password)}
              helperText={errors.password?.message}
            />
            <Button
              type="submit"
              variant="contained"
              size="large"
              disabled={isSubmitting}
              sx={{
                py: 1.4,
                borderRadius: 3,
                fontSize: 15,
                background: 'linear-gradient(135deg, #0B1F3A 0%, #174578 100%)',
              }}
            >
              {isSubmitting ? t('auth.signingIn') : t('auth.signIn')}
            </Button>
          </Stack>

          {import.meta.env.DEV && (
            <Box sx={{ mt: 3, pt: 2, borderTop: '1px dashed #CBD5E1' }}>
              <Typography variant="caption" color="text.secondary" display="block" gutterBottom>
                {t('auth.quickDemo')} (Demo@123):
              </Typography>
              <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 0.75 }}>
                {DEV_ACCOUNTS.map((acc) => (
                  <Chip
                    key={acc.role}
                    label={acc.role}
                    size="small"
                    variant="outlined"
                    clickable
                    onClick={() => {
                      setValue('email', acc.email);
                      setValue('password', 'Demo@123');
                    }}
                  />
                ))}
              </Box>
            </Box>
          )}
          <InstallAppBanner />
          {!isCapacitorNative() && (
            <Box sx={{ mt: 2, textAlign: 'center' }}>
              <Button
                component="a"
                href="/downloads/VehicleCare360.apk"
                download="VehicleCare360.apk"
                variant="outlined"
                size="small"
                fullWidth
                startIcon={<Android />}
                sx={{ borderRadius: 3 }}
              >
                {t('app.downloadApk')}
              </Button>
            </Box>
          )}
        </CardContent>
      </Card>
    </Box>
  );
};
