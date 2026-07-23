import axios, { AxiosError, InternalAxiosRequestConfig } from 'axios';

const STORAGE_KEY_ACCESS = 'wordbuddy.admin.accessToken';
const STORAGE_KEY_REFRESH = 'wordbuddy.admin.refreshToken';

const client = axios.create({
  baseURL: '/api',
  timeout: 15000,
});

let isRefreshing = false;
let queuedRequests: Array<{
  resolve: (token: string) => void;
  reject: (error: unknown) => void;
}> = [];

function generateIdempotencyKey(): string {
  return `${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
}

client.interceptors.request.use(
  (config: InternalAxiosRequestConfig) => {
    const token = localStorage.getItem(STORAGE_KEY_ACCESS);
    if (token) {
      config.headers.Authorization = `Bearer ${token}`;
    }
    if (
      config.method &&
      ['post', 'put', 'patch', 'delete'].includes(config.method.toLowerCase())
    ) {
      if (!config.headers['X-Idempotency-Key']) {
        config.headers['X-Idempotency-Key'] = generateIdempotencyKey();
      }
    }
    return config;
  },
  (error) => Promise.reject(error),
);

async function refreshAccessToken(): Promise<string> {
  const refreshToken = localStorage.getItem(STORAGE_KEY_REFRESH);
  if (!refreshToken) {
    throw new Error('No refresh token available');
  }
  const response = await axios.post('/api/auth/refresh', { refreshToken });
  const { accessToken, refreshToken: newRefreshToken } = response.data;
  localStorage.setItem(STORAGE_KEY_ACCESS, accessToken);
  localStorage.setItem(STORAGE_KEY_REFRESH, newRefreshToken);
  return accessToken;
}

client.interceptors.response.use(
  (response) => response,
  async (error: AxiosError) => {
    const originalRequest = error.config as InternalAxiosRequestConfig & {
      _retry?: boolean;
    };
    if (error.response?.status === 401 && !originalRequest._retry) {
      if (isRefreshing) {
        return new Promise((resolve, reject) => {
          queuedRequests.push({ resolve, reject });
        }).then((token) => {
          originalRequest.headers.Authorization = `Bearer ${token}`;
          return client(originalRequest);
        });
      }

      originalRequest._retry = true;
      isRefreshing = true;
      try {
        const newToken = await refreshAccessToken();
        queuedRequests.forEach((req) => req.resolve(newToken));
        queuedRequests = [];
        originalRequest.headers.Authorization = `Bearer ${newToken}`;
        return client(originalRequest);
      } catch (refreshError) {
        queuedRequests.forEach((req) => req.reject(refreshError));
        queuedRequests = [];
        localStorage.removeItem(STORAGE_KEY_ACCESS);
        localStorage.removeItem(STORAGE_KEY_REFRESH);
        window.location.href = '/login';
        return Promise.reject(refreshError);
      } finally {
        isRefreshing = false;
      }
    }
    return Promise.reject(error);
  },
);

export default client;
