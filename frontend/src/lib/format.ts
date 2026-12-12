import { AxiosError } from 'axios';
import type { MovementStatus, PaymentStatus, ProblemDetail, TransactionType } from '../api/types';

const brl = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });
const dateTime = new Intl.DateTimeFormat('pt-BR', { dateStyle: 'short', timeStyle: 'short' });
const dateOnly = new Intl.DateTimeFormat('pt-BR', { dateStyle: 'short', timeZone: 'UTC' });

export const money = (value: number | null | undefined) => (value == null ? '—' : brl.format(value));

export const formatDateTime = (iso: string) => dateTime.format(new Date(iso));

/** Datas "puras" (yyyy-MM-dd) não têm fuso: formatamos em UTC para não "voltar um dia". */
export const formatDate = (isoDate: string) => dateOnly.format(new Date(`${isoDate}T00:00:00Z`));

/** yyyy-MM-dd no fuso local (para inputs type="date"). */
export function toInputDate(date: Date): string {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, '0');
  const d = String(date.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

export const typeLabel: Record<TransactionType, string> = {
  DEPOSIT: 'Depósito',
  TRANSFER: 'Transferência',
  PAYMENT: 'Pagamento',
};

export const paymentStatusLabel: Record<PaymentStatus, string> = {
  PENDING: 'Pendente',
  PROCESSING: 'Processando',
  COMPLETED: 'Concluído',
  FAILED: 'Falhou',
  CANCELLED: 'Cancelado',
};

export const movementStatusLabel: Record<MovementStatus, string> = {
  COMPLETED: 'Concluída',
  FAILED: 'Falhou',
  CANCELLED: 'Cancelada',
};

/** Extrai uma mensagem amigável do Problem Details (RFC 9457) devolvido pelo backend. */
export function errorMessage(error: unknown): string {
  if (error instanceof AxiosError) {
    if (!error.response) {
      return 'Não foi possível conectar ao servidor. Verifique sua conexão e tente novamente.';
    }
    const problem = error.response.data as ProblemDetail | undefined;
    if (problem?.errors) {
      return Object.values(problem.errors).join(' ');
    }
    if (problem?.detail) {
      return problem.detail;
    }
    if (error.response.status >= 500) {
      return 'O serviço está temporariamente indisponível. Tente novamente em instantes.';
    }
  }
  return 'Ocorreu um erro inesperado.';
}

/** Converte "1.234,56" ou "1234.56" em número; null se inválido ou com mais de 2 casas. */
export function parseAmount(input: string): number | null {
  const normalized = input.trim().replace(/\./g, '').replace(',', '.');
  const raw = input.includes(',') ? normalized : input.trim();
  if (!/^\d+(\.\d{1,2})?$/.test(raw)) {
    return null;
  }
  const value = Number(raw);
  return value > 0 ? value : null;
}
