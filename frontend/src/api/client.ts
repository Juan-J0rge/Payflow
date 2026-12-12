import axios, { AxiosError, type InternalAxiosRequestConfig } from 'axios';
import type { TokenResponse } from './types';

/**
 * Cliente HTTP único da aplicação.
 *
 * Segurança dos tokens:
 * - access token (15 min) fica APENAS em memória (variável abaixo), nunca em localStorage —
 *   um script injetado (XSS) não consegue lê-lo de um armazenamento persistente;
 * - refresh token fica em cookie HttpOnly (o JavaScript nem enxerga), enviado só para /api/auth.
 *
 * Ao receber 401, tentamos renovar o access token UMA vez e repetimos a requisição.
 * "Single-flight": se 5 requisições derem 401 ao mesmo tempo, só uma chamada de refresh é feita
 * e as outras esperam por ela (o refresh token é rotativo: duas renovações paralelas fariam
 * o backend detectar "reuso" e encerrar a sessão).
 */

let accessToken: string | null = null;
let onSessionExpired: (() => void) | null = null;
let refreshInFlight: Promise<TokenResponse> | null = null;

export function setAccessToken(token: string | null) {
  accessToken = token;
}

export function setSessionExpiredHandler(handler: () => void) {
  onSessionExpired = handler;
}

export const api = axios.create({
  baseURL: '/',
  withCredentials: true,
  timeout: 15000,
});

api.interceptors.request.use((config) => {
  if (accessToken) {
    config.headers.Authorization = `Bearer ${accessToken}`;
  }
  return config;
});

export function refreshSession(): Promise<TokenResponse> {
  if (!refreshInFlight) {
    refreshInFlight = axios
      .post<TokenResponse>('/api/auth/refresh', null, { withCredentials: true })
      .then((res) => {
        setAccessToken(res.data.accessToken);
        return res.data;
      })
      .finally(() => {
        refreshInFlight = null;
      });
  }
  return refreshInFlight;
}

type RetriableConfig = InternalAxiosRequestConfig & { _retried?: boolean };

api.interceptors.response.use(
  (response) => response,
  async (error: AxiosError) => {
    const original = error.config as RetriableConfig | undefined;
    const isAuthCall = original?.url?.startsWith('/api/auth/');
    if (error.response?.status === 401 && original && !original._retried && !isAuthCall) {
      original._retried = true;
      try {
        await refreshSession();
        return api(original);
      } catch {
        setAccessToken(null);
        onSessionExpired?.();
      }
    }
    return Promise.reject(error);
  },
);

/** Chave de idempotência nova por TENTATIVA de operação (não por clique repetido). */
export function newIdempotencyKey(): string {
  return crypto.randomUUID();
}
