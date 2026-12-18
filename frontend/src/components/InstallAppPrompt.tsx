import React, { useEffect, useState } from 'react';
import { Alert, Button, IconButton } from '@mui/material';
import { Close, GetApp } from '@mui/icons-material';
import { useTranslation } from 'react-i18next';

interface BeforeInstallPromptEvent extends Event {
  prompt: () => Promise<void>;
  userChoice: Promise<{ outcome: 'accepted' | 'dismissed' }>;
}

export function isCapacitorNative(): boolean {
  if (typeof window === 'undefined') return false;
  return Boolean(
    (window as { Capacitor?: { isNativePlatform?: () => boolean } }).Capacitor?.isNativePlatform?.()
  );
}

function isAlreadyInstalled(): boolean {
  if (typeof window === 'undefined') return true;
  const standaloneMedia = typeof window.matchMedia === 'function' && window.matchMedia('(display-mode: standalone)').matches;
  const iosStandalone = Boolean((navigator as { standalone?: boolean }).standalone);
  return standaloneMedia || iosStandalone || isCapacitorNative();
}

function isIosSafari(): boolean {
  if (typeof navigator === 'undefined') return false;
  const ua = navigator.userAgent || '';
  return /iPhone|iPad|iPod/i.test(ua) && !/CriOS|FxiOS/i.test(ua);
}

export function usePwaInstall() {
  const [deferredPrompt, setDeferredPrompt] = useState<BeforeInstallPromptEvent | null>(null);
  const [installed, setInstalled] = useState<boolean>(isAlreadyInstalled);

  useEffect(() => {
    const onBeforeInstall = (e: Event) => {
      e.preventDefault();
      setDeferredPrompt(e as BeforeInstallPromptEvent);
    };
    const onInstalled = () => {
      setInstalled(true);
      setDeferredPrompt(null);
    };
    window.addEventListener('beforeinstallprompt', onBeforeInstall);
    window.addEventListener('appinstalled', onInstalled);
    return () => {
      window.removeEventListener('beforeinstallprompt', onBeforeInstall);
      window.removeEventListener('appinstalled', onInstalled);
    };
  }, []);

  const triggerInstall = async () => {
    if (!deferredPrompt) return false;
    await deferredPrompt.prompt();
    const choice = await deferredPrompt.userChoice;
    if (choice.outcome === 'accepted') {
      setInstalled(true);
    }
    setDeferredPrompt(null);
    return choice.outcome === 'accepted';
  };

  return {
    canPrompt: !installed && Boolean(deferredPrompt),
    showIosHint: !installed && !deferredPrompt && isIosSafari(),
    triggerInstall,
  };
}

export const InstallAppBanner: React.FC = () => {
  const { t } = useTranslation();
  const { canPrompt, showIosHint, triggerInstall } = usePwaInstall();
  const [dismissed, setDismissed] = useState<boolean>(() => {
    try {
      return sessionStorage.getItem('vc360_install_dismissed') === '1';
    } catch {
      return false;
    }
  });

  if (dismissed || (!canPrompt && !showIosHint)) {
    return null;
  }

  const dismiss = () => {
    setDismissed(true);
    try {
      sessionStorage.setItem('vc360_install_dismissed', '1');
    } catch {
      // Ignore storage errors
    }
  };

  return (
    <Alert
      severity="info"
      icon={<GetApp fontSize="small" />}
      sx={{ mt: 2, borderRadius: 3, alignItems: 'center' }}
      action={
        <>
          {canPrompt && (
            <Button size="small" variant="contained" color="primary" onClick={() => void triggerInstall()} sx={{ mr: 0.5 }}>
              {t('app.installApp')}
            </Button>
          )}
          <IconButton size="small" aria-label={t('app.close')} onClick={dismiss}>
            <Close fontSize="small" />
          </IconButton>
        </>
      }
    >
      {canPrompt ? t('app.installBanner') : t('app.installIosHint')}
    </Alert>
  );
};
