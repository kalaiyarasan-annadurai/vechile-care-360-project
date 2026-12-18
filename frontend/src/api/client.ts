import axios, { AxiosError, InternalAxiosRequestConfig } from 'axios';

const baseURL = import.meta.env.VITE_API_BASE_URL || '/api/v1';

export const apiClient = axios.create({
  baseURL,
  timeout: 20000,
});

const TOKEN_KEY = 'vc360_access_token';
const REFRESH_KEY = 'vc360_refresh_token';
const BRANCH_KEY = 'vc360_branch_id';

export const tokenStorage = {
  getAccess: () => localStorage.getItem(TOKEN_KEY),
  getRefresh: () => localStorage.getItem(REFRESH_KEY),
  getBranchId: () => localStorage.getItem(BRANCH_KEY),
  setTokens: (access: string, refresh: string) => {
    localStorage.setItem(TOKEN_KEY, access);
    localStorage.setItem(REFRESH_KEY, refresh);
  },
  setBranchId: (branchId: string) => {
    localStorage.setItem(BRANCH_KEY, branchId);
  },
  clear: () => {
    localStorage.removeItem(TOKEN_KEY);
    localStorage.removeItem(REFRESH_KEY);
    localStorage.removeItem(BRANCH_KEY);
  },
};

apiClient.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  const token = tokenStorage.getAccess();
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  const branchId = tokenStorage.getBranchId();
  if (branchId) {
    config.headers['X-Branch-Id'] = branchId;
  }
  return config;
});

let refreshPromise: Promise<string | null> | null = null;

apiClient.interceptors.response.use(
  (res) => res,
  async (error: AxiosError) => {
    const original = error.config as (InternalAxiosRequestConfig & { _retry?: boolean }) | undefined;
    if (error.response?.status === 401 && original && !original._retry && !original.url?.includes('/auth/login')) {
      original._retry = true;
      const refreshToken = tokenStorage.getRefresh();
      if (!refreshToken) {
        tokenStorage.clear();
        window.location.href = '/login';
        return Promise.reject(error);
      }
      if (!refreshPromise) {
        refreshPromise = axios
          .post(`${baseURL}/auth/refresh`, { refreshToken })
          .then((r) => {
            const data = r.data?.data;
            if (data?.accessToken && data?.refreshToken) {
              tokenStorage.setTokens(data.accessToken, data.refreshToken);
              return data.accessToken as string;
            }
            return null;
          })
          .catch(() => {
            tokenStorage.clear();
            return null;
          })
          .finally(() => {
            refreshPromise = null;
          });
      }
      const newAccess = await refreshPromise;
      if (newAccess) {
        original.headers.Authorization = `Bearer ${newAccess}`;
        return apiClient(original);
      }
      window.location.href = '/login';
    }
    return Promise.reject(error);
  }
);

export function unwrap<T>(response: { data: { data: T } }): T {
  return response.data.data;
}

export function extractErrorMessage(err: unknown, fallback = 'Operation failed'): string {
  if (axios.isAxiosError(err)) {
    const apiErr = err.response?.data?.error;
    if (apiErr?.fieldErrors) {
      return Object.entries(apiErr.fieldErrors)
        .map(([k, v]) => `${k}: ${v}`)
        .join(', ');
    }
    return apiErr?.message || err.message || fallback;
  }
  return fallback;
}
