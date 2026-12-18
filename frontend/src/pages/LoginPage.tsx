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
import { DirectionsCar, Translate } from '@mui/icons-material';
import { useForm } from 'react-hook-form';
import { z } from 'zod';
import { zodResolver } from '@hookform/resolvers/zod';
import { useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from '../auth/AuthContext';
import { extractErrorMessage } from '../api/client';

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
        minHeight: '100vh',
        display: 'flex',
        alignItems: 'center',
        justifyContent: 'center',
        background: 'linear-gradient(135deg, #091A2B 0%, #0F2942 55%, #1E4976 100%)',
        p: 2,
      }}
    >
      <Card sx={{ maxWidth: 440, width: '100%', p: 1 }}>
        <CardContent>
          <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 2 }}>
            <Box sx={{ display: 'flex', alignItems: 'center', gap: 1 }}>
              <DirectionsCar color="primary" fontSize="large" />
              <Box>
                <Typography variant="h6" color="primary.main">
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
              startAdornment={<Translate fontSize="small" sx={{ mr: 0.5 }} />}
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
            <Alert severity="error" sx={{ mb: 2 }}>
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
            <Button type="submit" variant="contained" size="large" disabled={isSubmitting}>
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
        </CardContent>
      </Card>
    </Box>
  );
};
