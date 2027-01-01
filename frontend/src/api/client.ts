import axios from 'axios';

let accessToken: string | null = null;

export function setAccessToken(token: string | null) {
  accessToken = token;
}

export function getAccessToken() {
  return accessToken;
}

export const apiClient = axios.create({
  baseURL: '/api',
  withCredentials: true,
  withXSRFToken: true,
});

apiClient.interceptors.request.use((config) => {
  if (accessToken && config.url?.startsWith('/registrations')) {
    config.headers.Authorization = `Bearer ${accessToken}`;
  }
  return config;
});

export function samlLogout() {
  return axios.post('/logout', null, {
    withCredentials: true,
    withXSRFToken: true,
    maxRedirects: 0,
    validateStatus: (status) => status >= 200 && status < 400,
  });
}

export function problemDetail(error: unknown): string {
  if (axios.isAxiosError(error)) {
    const detail = error.response?.data?.detail;
    if (typeof detail === 'string' && detail.length > 0) {
      return detail;
    }
    if (error.response?.status === 401) {
      return '401 Unauthorized. The SAML session is not accepted on /api/registrations.';
    }
  }
  return 'Token request or API call failed.';
}
