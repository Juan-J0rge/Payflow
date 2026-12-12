import { useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link } from 'react-router';
import { newIdempotencyKey } from '../api/client';
import { accountApi } from '../api/endpoints';
import type { Account } from '../api/types';
import { Alert, Badge, Button, Card, Empty, Field, Input, PageTitle, Spinner } from '../components/ui';
import { errorMessage, formatDateTime, money, parseAmount } from '../lib/format';

const statusLabel = { ACTIVE: 'Ativa', BLOCKED: 'Bloqueada', CLOSED: 'Encerrada' } as const;

function DepositForm({ account, onDone }: { account: Account; onDone: (msg: string) => void }) {
  const queryClient = useQueryClient();
  const [amount, setAmount] = useState('');
  const [description, setDescription] = useState('');
  // A chave é gerada UMA vez por formulário: um duplo clique ou um retry de rede reutiliza
  // a mesma chave, e o backend devolve o mesmo depósito em vez de creditar duas vezes.
  const [idemKey, setIdemKey] = useState(newIdempotencyKey);
  const [error, setError] = useState<string | null>(null);

  const deposit = useMutation({
    mutationFn: (value: number) =>
      accountApi.deposit(account.id, { amount: value, description: description || undefined }, idemKey),
    onSuccess: (receipt) => {
      queryClient.invalidateQueries({ queryKey: ['accounts'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard'] });
      setAmount('');
      setDescription('');
      setIdemKey(newIdempotencyKey());
      onDone(`Depósito de ${money(receipt.amount)} realizado. Novo saldo: ${money(receipt.balanceAfter)}.`);
    },
    onError: (err) => setError(errorMessage(err)),
  });

  function onSubmit(e: FormEvent) {
    e.preventDefault();
    setError(null);
    const value = parseAmount(amount);
    if (value === null) {
      setError('Informe um valor válido, maior que zero e com até 2 casas decimais.');
      return;
    }
    deposit.mutate(value);
  }

  return (
    <form onSubmit={onSubmit} className="mt-4 space-y-3 border-t border-slate-100 dark:border-slate-800 pt-4">
      {error && <Alert>{error}</Alert>}
      <div className="grid gap-3 sm:grid-cols-2">
        <Field label="Valor (R$)" hint="Limite por depósito: R$ 5.000,00">
          <Input inputMode="decimal" placeholder="100,00" value={amount} onChange={(e) => setAmount(e.target.value)} />
        </Field>
        <Field label="Descrição (opcional)">
          <Input maxLength={140} value={description} onChange={(e) => setDescription(e.target.value)} />
        </Field>
      </div>
      <Button type="submit" loading={deposit.isPending}>
        Depositar
      </Button>
    </form>
  );
}

function AccountCard({ account, onMessage }: { account: Account; onMessage: (kind: 'success' | 'error', msg: string) => void }) {
  const queryClient = useQueryClient();
  const [depositOpen, setDepositOpen] = useState(false);
  const close = useMutation({
    mutationFn: () => accountApi.close(account.id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['accounts'] });
      onMessage('success', `Conta ${account.number} encerrada.`);
    },
    onError: (err) => onMessage('error', errorMessage(err)),
  });

  return (
    <Card>
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <p className="text-sm text-slate-500 dark:text-slate-400">
            Agência {account.branch} · Conta <span className="font-medium text-slate-800 dark:text-slate-100">{account.number}</span>
          </p>
          <p className="tabular mt-1 text-2xl font-semibold">{money(account.balance)}</p>
          <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">Aberta em {formatDateTime(account.createdAt)}</p>
        </div>
        <Badge value={account.status} label={statusLabel[account.status]} />
      </div>
      {account.status === 'BLOCKED' && account.statusReason && (
        <p className="mt-3 text-sm text-red-700 dark:text-red-400">Motivo do bloqueio: {account.statusReason}</p>
      )}
      <div className="mt-4 flex flex-wrap gap-2">
        {account.status === 'ACTIVE' && (
          <Button variant="secondary" onClick={() => setDepositOpen((o) => !o)}>
            {depositOpen ? 'Fechar depósito' : 'Depositar'}
          </Button>
        )}
        <Link
          to={`/accounts/${account.id}/statement`}
          className="inline-flex items-center rounded-lg px-4 py-2 text-sm font-medium text-slate-700 dark:text-slate-200 ring-1 ring-slate-300 dark:ring-slate-700 hover:bg-slate-50 dark:hover:bg-slate-800"
        >
          Extrato
        </Link>
        {account.status === 'ACTIVE' && (
          <Button
            variant="ghost"
            loading={close.isPending}
            onClick={() => {
              if (window.confirm(`Encerrar a conta ${account.number}? Ela precisa estar com saldo zero e a ação é irreversível.`)) {
                close.mutate();
              }
            }}
          >
            Encerrar
          </Button>
        )}
      </div>
      {depositOpen && account.status === 'ACTIVE' && (
        <DepositForm account={account} onDone={(msg) => onMessage('success', msg)} />
      )}
    </Card>
  );
}

export function AccountsPage() {
  const queryClient = useQueryClient();
  const [message, setMessage] = useState<{ kind: 'success' | 'error'; text: string } | null>(null);
  const accounts = useQuery({ queryKey: ['accounts'], queryFn: accountApi.list });
  const open = useMutation({
    mutationFn: accountApi.open,
    onSuccess: (acc) => {
      queryClient.invalidateQueries({ queryKey: ['accounts'] });
      setMessage({ kind: 'success', text: `Conta ${acc.number} aberta com sucesso.` });
    },
    onError: (err) => setMessage({ kind: 'error', text: errorMessage(err) }),
  });

  return (
    <>
      <PageTitle
        title="Minhas contas"
        subtitle="Cada usuário pode ter até 3 contas."
        actions={
          <Button onClick={() => open.mutate()} loading={open.isPending}>
            Abrir nova conta
          </Button>
        }
      />
      {message && (
        <div className="mb-4">
          <Alert kind={message.kind}>{message.text}</Alert>
        </div>
      )}
      {accounts.isLoading && <Spinner />}
      {accounts.error && <Alert>{errorMessage(accounts.error)}</Alert>}
      {accounts.data && accounts.data.length === 0 && <Empty>Você ainda não tem contas.</Empty>}
      <div className="grid gap-4 md:grid-cols-2">
        {accounts.data?.map((a) => (
          <AccountCard key={a.id} account={a} onMessage={(kind, text) => setMessage({ kind, text })} />
        ))}
      </div>
    </>
  );
}
