import axios, { AxiosError } from 'axios';
import type { ApiErrorResponse } from '../types/auth';
import { tokenStorage } from '../utils/tokenStorage';

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL?.trim() || '/api';

export const apiClient = axios.create({
  baseURL: API_BASE_URL,
  headers: {
    'Content-Type': 'application/json',
  },
  timeout: 15000,
});

type UnauthorizedListener = () => void;
const unauthorizedListeners = new Set<UnauthorizedListener>();

export function onUnauthorized(listener: UnauthorizedListener): () => void {
  unauthorizedListeners.add(listener);
  return () => {
    unauthorizedListeners.delete(listener);
  };
}

apiClient.interceptors.request.use((config) => {
  const requestUrl = config.url ?? '';
  const isPublicAuthEndpoint =
    requestUrl.includes('/auth/login') || requestUrl.includes('/auth/register');

  if (!isPublicAuthEndpoint) {
    const token = tokenStorage.get();
    if (token) {
      config.headers.Authorization = `Bearer ${token}`;
    }
  }
  return config;
});

apiClient.interceptors.response.use(
  (response) => response,
  (error: AxiosError<ApiErrorResponse>) => {
    const status = error.response?.status;
    const requestUrl = error.config?.url ?? '';
    const isAuthCredentialEndpoint =
      requestUrl.includes('/auth/login') || requestUrl.includes('/auth/register');

    if (status === 401 && !isAuthCredentialEndpoint) {
      tokenStorage.clear();
      unauthorizedListeners.forEach((listener) => listener());
    }

    return Promise.reject(error);
  }
);

export function extractApiError(error: unknown): {
  message: string;
  fieldErrors: Record<string, string>;
  status?: number;
} {
  if (axios.isAxiosError<ApiErrorResponse>(error)) {
    const data = error.response?.data;
    if (data && typeof data === 'object' && typeof data.message === 'string') {
      return {
        message: data.message,
        fieldErrors: data.fieldErrors ?? {},
        status: error.response?.status,
      };
    }

    if (error.code === 'ECONNABORTED') {
      return {
        message: 'Request timed out. Please verify the backend server is running.',
        fieldErrors: {},
      };
    }

    if (!error.response) {
      return {
        message: 'Unable to reach the server. Please make sure the backend is running.',
        fieldErrors: {},
      };
    }

    return {
      message: `Request failed with status ${error.response.status}.`,
      fieldErrors: {},
      status: error.response.status,
    };
  }

  return {
    message: 'An unexpected error occurred. Please try again.',
    fieldErrors: {},
  };
}
