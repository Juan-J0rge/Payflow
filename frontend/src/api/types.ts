// Tipos espelhando os DTOs do backend (docs/04-contratos-e-convencoes.md).
// Valores monetários chegam como number no JSON (BigDecimal serializado); só os exibimos.

export type Role = 'USER' | 'ADMIN';

export interface User {
  id: string;
  fullName: string;
  email: string;
  role: Role;
  createdAt: string;
}

export interface TokenResponse {
  accessToken: string;
  tokenType: string;
  expiresIn: number;
  user: User;
}

export interface Page<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export type AccountStatus = 'ACTIVE' | 'BLOCKED' | 'CLOSED';

export interface Account {
  id: string;
  branch: string;
  number: string;
  ownerName: string;
  balance: number;
  status: AccountStatus;
  statusReason: string | null;
  createdAt: string;
}

export interface AdminAccount extends Account {
  userId: string;
}

export interface AccountLookup {
  number: string;
  branch: string;
  ownerName: string;
  status: AccountStatus;
}

export type TransactionType = 'DEPOSIT' | 'TRANSFER' | 'PAYMENT';

export interface TransactionReceipt {
  transactionId: string;
  type: TransactionType;
  amount: number;
  description: string | null;
  sourceAccountNumber: string | null;
  destinationAccountNumber: string | null;
  counterpartyName: string | null;
  balanceAfter: number | null;
  createdAt: string;
}

export interface StatementEntry {
  entryId: string;
  transactionId: string;
  type: TransactionType;
  direction: 'DEBIT' | 'CREDIT';
  amount: number;
  balanceAfter: number;
  counterpartyAccountNumber: string | null;
  counterpartyName: string | null;
  description: string | null;
  createdAt: string;
}

export type PaymentStatus = 'PENDING' | 'PROCESSING' | 'COMPLETED' | 'FAILED' | 'CANCELLED';

export interface Payment {
  id: string;
  accountId: string;
  accountNumber: string;
  beneficiaryName: string;
  billCode: string;
  amount: number;
  description: string | null;
  status: PaymentStatus;
  failureReason: string | null;
  transactionId: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface PaymentDetail extends Payment {
  history: { fromStatus: PaymentStatus | null; toStatus: PaymentStatus; reason: string | null; changedAt: string }[];
}

export type MovementDirection = 'IN' | 'OUT';
export type MovementStatus = 'COMPLETED' | 'FAILED' | 'CANCELLED';

export interface Movement {
  id: string;
  referenceId: string;
  accountId: string;
  accountNumber: string | null;
  type: TransactionType;
  direction: MovementDirection;
  status: MovementStatus;
  amount: number;
  counterpartyName: string | null;
  counterpartyAccountNumber: string | null;
  description: string | null;
  occurredAt: string;
}

export interface DashboardSummary {
  from: string;
  to: string;
  totalIn: number;
  totalOut: number;
  net: number;
  transactionCount: number;
  recent: Movement[];
  daily: { date: string; totalIn: number; totalOut: number }[];
}

export type NotificationType =
  | 'TRANSFER_SENT'
  | 'TRANSFER_RECEIVED'
  | 'DEPOSIT_COMPLETED'
  | 'PAYMENT_COMPLETED'
  | 'PAYMENT_FAILED'
  | 'PAYMENT_CANCELLED';

export interface AppNotification {
  id: string;
  type: NotificationType;
  title: string;
  message: string;
  referenceId: string | null;
  read: boolean;
  createdAt: string;
}

/** Erro padrão RFC 9457 (Problem Details) devolvido por todos os serviços. */
export interface ProblemDetail {
  title?: string;
  status?: number;
  detail?: string;
  code?: string;
  errors?: Record<string, string>;
}
