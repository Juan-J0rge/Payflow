import { useState, type FormEvent } from 'react';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { newIdempotencyKey } from '../api/client';
import { accountApi, paymentApi } from '../api/endpoints';
import type { Payment, PaymentStatus } from '../api/types';
import { Alert, Badge, Button, Card, Empty, Field, Input, PageTitle, Pager, Select, Spinner } from '../components/ui';
import { errorMessage, formatDateTime, money, parseAmount, paymentStatusLabel } from '../lib/format';

function NewPaymentForm({ onCreated }: { onCreated: (p: Payment) => void }) {
  const accounts = useQuery({ queryKey: ['accounts'], queryFn: accountApi.list });
  const active = (accounts.data ?? []).filter((a) => a.status === 'ACTIVE');
  const [form, setForm] = useState({ accountId: '', beneficiaryName: '', billCode: '', amount: '', description: '' });
  const [idemKey, setIdemKey] = useState(newIdempotencyKey);
  const [error, setError] = useState<string | null>(null);
  const accountId = form.accountId || active[0]?.id || '';

  const create = useMutation({
    mutationFn: (amount: number) =>
      paymentApi.create(
        {
          accountId,
          beneficiaryName: form.beneficiaryName.trim(),
          billCode: form.billCode.trim(),
          amount,
          description: form.description || undefined,
        },
        idemKey,
      ),
    onSuccess: (p) => {
      setForm((f) => ({ ...f, beneficiaryName: '', billCode: '', amount: '', description: '' }));
      setIdemKey(newIdempotencyKey());
      onCreated(p);
    },
    onError: (err) => setError(errorMessage(err)),
  });

  const set = (key: keyof typeof form) => (e: React.ChangeEvent<HTMLInputElement | HTMLSelectElement>) =>
    setForm((f) => ({ ...f, [key]: e.target.value }));

  function onSubmit(e: FormEvent) {
    e.preventDefault();
    setError(null);
    const amount = parseAmount(form.amount);
    if (!accountId) return setError('Você precisa de uma conta ativa.');
    if (form.beneficiaryName.trim().length < 2) return setError('Informe o beneficiário.');
    if (!/^\d{1,48}$/.test(form.billCode.trim())) return setError('O código da cobrança deve ter de 1 a 48 dígitos.');
    if (amount === null) return setError('Informe um valor válido, maior que zero e com até 2 casas decimais.');
    create.mutate(amount);
  }

  return (
    <form onSubmit={onSubmit} className="space-y-3">
      {error && <Alert>{error}</Alert>}
      <Field label="Pagar com a conta">
        <Select value={accountId} onChange={set('accountId')}>
          {active.length === 0 && <option value="">Nenhuma conta ativa</option>}
          {active.map((a) => (
            <option key={a.id} value={a.id}>
              {a.number} — saldo {money(a.balance)}
            </option>
          ))}
        </Select>
      </Field>
      <Field label="Beneficiário">
        <Input value={form.beneficiaryName} onChange={set('beneficiaryName')} placeholder="Energia Exemplo S.A." />
      </Field>
      <Field label="Código da cobrança (simulado)" hint="Apenas dígitos. Não é um boleto real.">
        <Input inputMode="numeric" value={form.billCode} onChange={set('billCode')} />
      </Field>
      <Field label="Valor (R$)">
        <Input inputMode="decimal" value={form.amount} onChange={set('amount')} placeholder="120,00" />
      </Field>
      <Field label="Descrição (opcional)">
        <Input maxLength={140} value={form.description} onChange={set('description')} />
      </Field>
      <Button type="submit" loading={create.isPending} disabled={active.length === 0}>
        Criar pagamento
      </Button>
      <p className="text-xs text-slate-500 dark:text-slate-400">
        O pagamento é criado como <strong>pendente</strong>; o débito só acontece quando você confirmar.
      </p>
    </form>
  );
}

function PaymentDetails({ id }: { id: string }) {
  const detail = useQuery({ queryKey: ['payments', id], queryFn: () => paymentApi.get(id) });
  if (detail.isLoading) return <Spinner small />;
  if (!detail.data) return null;
  return (
    <ol className="mt-2 space-y-1 border-l-2 border-slate-200 dark:border-slate-800 pl-3 text-xs text-slate-600 dark:text-slate-300">
      {detail.data.history.map((h, i) => (
        <li key={i}>
          {formatDateTime(h.changedAt)} — {h.fromStatus ? `${paymentStatusLabel[h.fromStatus]} → ` : ''}
          {paymentStatusLabel[h.toStatus]}
          {h.reason && ` (${h.reason})`}
        </li>
      ))}
    </ol>
  );
}

function PaymentRow({ payment, onError }: { payment: Payment; onError: (msg: string) => void }) {
  const queryClient = useQueryClient();
  const [expanded, setExpanded] = useState(false);
  const refresh = () => {
    queryClient.invalidateQueries({ queryKey: ['payments'] });
    queryClient.invalidateQueries({ queryKey: ['accounts'] });
    queryClient.invalidateQueries({ queryKey: ['dashboard'] });
  };
  const confirm = useMutation({ mutationFn: () => paymentApi.confirm(payment.id), onSuccess: refresh, onError: (e) => onError(errorMessage(e)) });
  const cancel = useMutation({ mutationFn: () => paymentApi.cancel(payment.id), onSuccess: refresh, onError: (e) => onError(errorMessage(e)) });

  return (
    <li className="py-3">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <button className="min-w-0 text-left" onClick={() => setExpanded((x) => !x)} aria-expanded={expanded}>
          <p className="truncate text-sm font-medium">{payment.beneficiaryName}</p>
          <p className="text-xs text-slate-500 dark:text-slate-400">
            {formatDateTime(payment.createdAt)} · conta {payment.accountNumber} · código {payment.billCode}
          </p>
          {payment.failureReason && <p className="text-xs text-red-700 dark:text-red-400">{payment.failureReason}</p>}
        </button>
        <div className="flex items-center gap-3">
          <span className="tabular text-sm font-semibold">{money(payment.amount)}</span>
          <Badge value={payment.status} label={paymentStatusLabel[payment.status]} />
          {payment.status === 'PENDING' && (
            <>
              <Button onClick={() => confirm.mutate()} loading={confirm.isPending} disabled={cancel.isPending}>
                Confirmar
              </Button>
              <Button variant="secondary" onClick={() => cancel.mutate()} loading={cancel.isPending} disabled={confirm.isPending}>
                Cancelar
              </Button>
            </>
          )}
          {payment.status === 'PROCESSING' && <Spinner small />}
        </div>
      </div>
      {expanded && <PaymentDetails id={payment.id} />}
    </li>
  );
}

export function PaymentsPage() {
  const queryClient = useQueryClient();
  const [status, setStatus] = useState<PaymentStatus | ''>('');
  const [page, setPage] = useState(0);
  const [message, setMessage] = useState<{ kind: 'success' | 'error'; text: string } | null>(null);

  const payments = useQuery({
    queryKey: ['payments', 'list', status, page],
    queryFn: () => paymentApi.list({ status, page }),
    placeholderData: keepPreviousData,
    // O débito é assíncrono (saga via RabbitMQ): enquanto houver pagamento PROCESSING,
    // consultamos a cada 2 s até ele chegar a COMPLETED ou FAILED.
    refetchInterval: (query) =>
      query.state.data?.content.some((p) => p.status === 'PROCESSING') ? 2000 : false,
  });

  return (
    <>
      <PageTitle title="Pagamentos" subtitle="Pagamento de cobranças simuladas." />
      {message && (
        <div className="mb-4">
          <Alert kind={message.kind}>{message.text}</Alert>
        </div>
      )}
      <div className="grid gap-6 lg:grid-cols-3">
        <Card title="Novo pagamento">
          <NewPaymentForm
            onCreated={(p) => {
              queryClient.invalidateQueries({ queryKey: ['payments'] });
              setMessage({ kind: 'success', text: `Pagamento de ${money(p.amount)} criado. Confirme-o na lista para efetivar.` });
            }}
          />
        </Card>
        <Card
          title="Meus pagamentos"
          className="lg:col-span-2"
          actions={
            <Select value={status} onChange={(e) => { setStatus(e.target.value as PaymentStatus | ''); setPage(0); }} className="w-44" aria-label="Filtrar por status">
              <option value="">Todos os status</option>
              {(Object.keys(paymentStatusLabel) as PaymentStatus[]).map((s) => (
                <option key={s} value={s}>
                  {paymentStatusLabel[s]}
                </option>
              ))}
            </Select>
          }
        >
          {payments.isLoading && <Spinner />}
          {payments.error && <Alert>{errorMessage(payments.error)}</Alert>}
          {payments.data && payments.data.content.length === 0 && <Empty>Nenhum pagamento encontrado.</Empty>}
          <ul className="divide-y divide-slate-100 dark:divide-slate-800">
            {payments.data?.content.map((p) => (
              <PaymentRow key={p.id} payment={p} onError={(text) => setMessage({ kind: 'error', text })} />
            ))}
          </ul>
          <Pager page={payments.data} onChange={setPage} />
        </Card>
      </div>
    </>
  );
}
