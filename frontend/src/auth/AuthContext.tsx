import React, { createContext, useContext, useEffect, useState } from 'react';
import { apiClient, tokenStorage, unwrap } from '../api/client';
import i18n from '../i18n';

export interface BranchSummary {
  id: string;
  code: string;
  name: string;
  stateCode: string;
  state: string;
  primary: boolean;
}

export interface UserProfile {
  id: string;
  organizationId: string;
  organizationName: string;
  primaryBranchId: string | null;
  fullName: string;
  email: string;
  mobile: string | null;
  preferredLanguage: string;
  roles: string[];
  permissions: string[];
  branches: BranchSummary[];
}

interface AuthContextValue {
  user: UserProfile | null;
  loading: boolean;
  activeBranchId: string;
  setActiveBranchId: (id: string) => void;
  login: (email: string, password: string) => Promise<void>;
  logout: () => Promise<void>;
  setLanguage: (lang: 'en' | 'ta') => Promise<void>;
  hasPermission: (perm: string) => boolean;
  hasAnyPermission: (...perms: string[]) => boolean;
  refreshProfile: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [user, setUser] = useState<UserProfile | null>(null);
  const [loading, setLoading] = useState(true);
  const [activeBranchId, setActiveBranchState] = useState<string>(tokenStorage.getBranchId() || '');

  const syncUser = (u: UserProfile) => {
    setUser(u);
    const savedBranch = tokenStorage.getBranchId();
    const validSaved = u.branches.some((b) => b.id === savedBranch);
    const nextBranch = validSaved ? savedBranch! : u.primaryBranchId || u.branches[0]?.id || '';
    if (nextBranch) {
      tokenStorage.setBranchId(nextBranch);
      setActiveBranchState(nextBranch);
    }
    const lang = u.preferredLanguage === 'ta' ? 'ta' : 'en';
    try { localStorage.setItem('vc360_lang', lang); } catch { /* ignore in test env */ }
    if (i18n.language !== lang) {
      i18n.changeLanguage(lang);
    }
  };

  const refreshProfile = async () => {
    const token = tokenStorage.getAccess();
    if (!token) {
      setLoading(false);
      return;
    }
    try {
      const profile = unwrap<UserProfile>(await apiClient.get('/auth/me'));
      syncUser(profile);
    } catch {
      tokenStorage.clear();
      setUser(null);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    refreshProfile();
  }, []);

  const login = async (email: string, password: string) => {
    const data = unwrap<{ accessToken: string; refreshToken: string; user: UserProfile }>(
      await apiClient.post('/auth/login', { email, password })
    );
    tokenStorage.setTokens(data.accessToken, data.refreshToken);
    syncUser(data.user);
  };

  const logout = async () => {
    try {
      await apiClient.post('/auth/logout', { refreshToken: tokenStorage.getRefresh() });
    } catch {
      // ignore network error on logout
    }
    tokenStorage.clear();
    setUser(null);
  };

  const setActiveBranchId = (id: string) => {
    tokenStorage.setBranchId(id);
    setActiveBranchState(id);
  };

  const setLanguage = async (lang: 'en' | 'ta') => {
    localStorage.setItem('vc360_lang', lang);
    await i18n.changeLanguage(lang);
    if (user) {
      const updated = unwrap<UserProfile>(await apiClient.patch('/auth/me/language', { language: lang }));
      setUser(updated);
    }
  };

  const hasPermission = (perm: string) => Boolean(user?.permissions.includes(perm));
  const hasAnyPermission = (...perms: string[]) => perms.some((p) => user?.permissions.includes(p));

  return (
    <AuthContext.Provider
      value={{
        user,
        loading,
        activeBranchId,
        setActiveBranchId,
        login,
        logout,
        setLanguage,
        hasPermission,
        hasAnyPermission,
        refreshProfile,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
};

export const useAuth = () => {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
};
