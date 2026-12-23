import axios, { AxiosError } from 'axios';

const TOKEN_KEY = 'insurance.accessToken';

export const api = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '/api',
  headers: { 'Content-Type': 'application/json' },
  timeout: 20000,
});

export function getStoredToken(): string | null {
  return localStorage.getItem(TOKEN_KEY);
}

export function storeToken(token: string | null): void {
  if (token) {
    localStorage.setItem(TOKEN_KEY, token);
  } else {
    localStorage.removeItem(TOKEN_KEY);
  }
}

api.interceptors.request.use((config) => {
  const token = getStoredToken();
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

// The AuthContext registers a listener for "token no longer valid" events.
type UnauthorizedListener = () => void;
let unauthorizedListener: UnauthorizedListener | null = null;

export function setUnauthorizedListener(listener: UnauthorizedListener | null): void {
  unauthorizedListener = listener;
}

api.interceptors.response.use(
  (response) => response,
  (error: AxiosError) => {
    const url = error.config?.url || '';
    const isAuthCall = url.includes('/auth/login') || url.includes('/auth/register');
    if (error.response?.status === 401 && !isAuthCall) {
      storeToken(null);
      if (unauthorizedListener) {
        unauthorizedListener();
      }
    }
    return Promise.reject(error);
  },
);

export interface ApiErrorInfo {
  status?: number;
  message: string;
  fieldErrors: Record<string, string>;
}

/** Turns an axios error into a friendly message plus optional field errors. */
export function toApiError(error: unknown): ApiErrorInfo {
  if (axios.isAxiosError(error)) {
    const data = error.response?.data as
      | { message?: string; fieldErrors?: Record<string, string> }
      | undefined;
    if (error.response) {
      return {
        status: error.response.status,
        message: data?.message || `Request failed with status ${error.response.status}`,
        fieldErrors: data?.fieldErrors || {},
      };
    }
    return {
      message: 'Cannot reach the server. Check that the backend is running and try again.',
      fieldErrors: {},
    };
  }
  return { message: 'Something went wrong. Please try again.', fieldErrors: {} };
}
