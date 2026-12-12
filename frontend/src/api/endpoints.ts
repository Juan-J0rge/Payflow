import { api } from './client';
import type {
  Account,
  AccountLookup,
  AccountStatus,
  AdminAccount,
  AppNotification,
  DashboardSummary,
  Movement,
  MovementDirection,
  MovementStatus,
  Page,
  Payment,
  PaymentDetail,
  PaymentStatus,
  StatementEntry,
  TokenResponse,
  TransactionReceipt,
  TransactionType,
  User,
} from './types';

/** Fuso do navegador: o backend agrupa "dias" no fuso de quem consulta. */
export const userZone = Intl.DateTimeFormat().resolvedOptions().timeZone;

const idem = (key: string) => ({ headers: { 'Idempotency-Key': key } });

/** Remove filtros vazios para não enviar "type=" na URL. */
function clean<T extends object>(params: T): Partial<T> {
  return Object.fromEntries(
    Object.entries(params).filter(([, v]) => v !== undefined && v !== null && v !== ''),
  ) as Partial<T>;
}

// ---------- auth-service ----------
export const authApi = {
  register: (body: { fullName: string; email: string; password: string }) =>
    api.post<User>('/api/auth/register', body).then((r) => r.data),
  login: (body: { email: string; password: string }) =>
    api.post<TokenResponse>('/api/auth/login', body).then((r) => r.data),
  logout: () => api.post('/api/auth/logout'),
  me: () => api.get<User>('/api/users/me').then((r) => r.data),
  adminUsers: (page: number) =>
    api.get<Page<User>>('/api/admin/users', { params: { page, size: 10 } }).then((r) => r.data),
};

// ---------- account-service ----------
export const accountApi = {
  list: () => api.get<Account[]>('/api/accounts').then((r) => r.data),
  get: (id: string) => api.get<Account>(`/api/accounts/${id}`).then((r) => r.data),
  open: () => api.post<Account>('/api/accounts').then((r) => r.data),
  close: (id: string) => api.post<Account>(`/api/accounts/${id}/close`).then((r) => r.data),
  lookup: (number: string) =>
    api.get<AccountLookup>('/api/accounts/lookup', { params: { number } }).then((r) => r.data),
  deposit: (id: string, body: { amount: number; description?: string }, key: string) =>
    api.post<TransactionReceipt>(`/api/accounts/${id}/deposits`, body, idem(key)).then((r) => r.data),
  statement: (id: string, params: { from?: string; to?: string; page: number }) =>
    api
      .get<Page<StatementEntry>>(`/api/accounts/${id}/statement`, {
        params: clean({ ...params, zone: userZone, size: 20 }),
      })
      .then((r) => r.data),
  transfer: (
    body: { sourceAccountId: string; destinationAccountNumber: string; amount: number; description?: string },
    key: string,
  ) => api.post<TransactionReceipt>('/api/transfers', body, idem(key)).then((r) => r.data),
  adminList: (params: { status?: AccountStatus | ''; page: number }) =>
    api
      .get<Page<AdminAccount>>('/api/admin/accounts', { params: clean({ ...params, size: 10 }) })
      .then((r) => r.data),
  adminChangeStatus: (id: string, body: { status: 'ACTIVE' | 'BLOCKED'; reason: string }) =>
    api.patch<AdminAccount>(`/api/admin/accounts/${id}/status`, body).then((r) => r.data),
};

// ---------- payment-service ----------
export const paymentApi = {
  create: (
    body: { accountId: string; beneficiaryName: string; billCode: string; amount: number; description?: string },
    key: string,
  ) => api.post<Payment>('/api/payments', body, idem(key)).then((r) => r.data),
  confirm: (id: string) => api.post<Payment>(`/api/payments/${id}/confirm`).then((r) => r.data),
  cancel: (id: string) => api.post<Payment>(`/api/payments/${id}/cancel`).then((r) => r.data),
  list: (params: { status?: PaymentStatus | ''; page: number }) =>
    api.get<Page<Payment>>('/api/payments', { params: clean({ ...params, size: 10 }) }).then((r) => r.data),
  get: (id: string) => api.get<PaymentDetail>(`/api/payments/${id}`).then((r) => r.data),
};

// ---------- transaction-service ----------
export interface HistoryFilters {
  from?: string;
  to?: string;
  type?: TransactionType | '';
  direction?: MovementDirection | '';
  status?: MovementStatus | '';
  accountId?: string;
  sort?: string;
  page: number;
}

export const transactionApi = {
  search: (filters: HistoryFilters) =>
    api
      .get<Page<Movement>>('/api/transactions', { params: clean({ ...filters, zone: userZone, size: 20 }) })
      .then((r) => r.data),
  dashboard: (params: { from?: string; to?: string }) =>
    api
      .get<DashboardSummary>('/api/dashboard/summary', { params: clean({ ...params, zone: userZone }) })
      .then((r) => r.data),
};

// ---------- notification-service ----------
export const notificationApi = {
  list: (params: { unreadOnly: boolean; page: number }) =>
    api.get<Page<AppNotification>>('/api/notifications', { params: { ...params, size: 20 } }).then((r) => r.data),
  unreadCount: () => api.get<{ count: number }>('/api/notifications/unread-count').then((r) => r.data.count),
  markRead: (id: string) => api.patch(`/api/notifications/${id}/read`),
  markAllRead: () => api.patch<{ updated: number }>('/api/notifications/read-all').then((r) => r.data),
};
