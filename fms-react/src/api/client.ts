import type { ApiErrorResponse } from './types';

const TOKEN_STORAGE_KEY = 'fms_bearer_token';
const DEFAULT_ERROR_MESSAGE = 'İşlem sırasında bir hata oluştu.';

export class ApiClientError extends Error {
  readonly status: number;
  readonly errorCode: string;

  constructor(status: number, errorCode: string, userMessage: string) {
    super(userMessage);
    this.name = 'ApiClientError';
    this.status = status;
    this.errorCode = errorCode;
  }
}

export function getStoredToken(): string | null {
  try {
    return window.sessionStorage.getItem(TOKEN_STORAGE_KEY);
  } catch {
    return null;
  }
}

export function setStoredToken(token: string | null): void {
  try {
    if (token && token.trim().length > 0) {
      window.sessionStorage.setItem(TOKEN_STORAGE_KEY, token.trim());
    } else {
      window.sessionStorage.removeItem(TOKEN_STORAGE_KEY);
    }
  } catch {
    // Ignore storage errors in restricted browsing contexts
  }
}

export async function apiRequest<T>(
  path: string,
  options: RequestInit = {}
): Promise<T> {
  const headers = new Headers(options.headers);
  if (!headers.has('Accept')) {
    headers.set('Accept', 'application/json');
  }
  if (options.body && !headers.has('Content-Type') && !(options.body instanceof FormData)) {
    headers.set('Content-Type', 'application/json');
  }

  const token = getStoredToken();
  if (token && !headers.has('Authorization')) {
    headers.set('Authorization', `Bearer ${token}`);
  }

  const response = await fetch(path, {
    ...options,
    headers,
    credentials: 'include',
  });

  if (!response.ok) {
    let errorCode = 'http_error';
    let userMessage = DEFAULT_ERROR_MESSAGE;
    try {
      const payload = (await response.json()) as Partial<ApiErrorResponse>;
      if (payload.error) {
        errorCode = payload.error;
      }
      if (payload.message) {
        userMessage = payload.message;
      }
    } catch {
      if (response.status === 401) {
        errorCode = 'unauthorized';
        userMessage = 'Kimlik doğrulama gerekli.';
      } else if (response.status === 403) {
        errorCode = 'forbidden';
        userMessage = 'Bu işlem için yetkiniz bulunmamaktadır.';
      } else if (response.status === 404) {
        errorCode = 'not_found';
        userMessage = 'İstenen kaynak bulunamadı.';
      }
    }
    throw new ApiClientError(response.status, errorCode, userMessage);
  }

  if (response.status === 204) {
    return undefined as T;
  }

  return (await response.json()) as T;
}
