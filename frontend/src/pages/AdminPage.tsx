import { useState } from 'react';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { accountApi, authApi } from '../api/endpoints';
import type { AccountStatus, AdminAccount } from '../api/types';
import { Alert, Badge, Button, Card, Empty, PageTitle, Pager, Select, Spinner } from '../components/ui';
import { errorMessage, formatDateTime, money } from '../lib/format';

function AccountsAdmin({ onMessage }: { onMessage: (kind: 'success' | 'error', text: string) => void }) {
  const queryClient = useQueryClient();
  const [status, setStatus] = useState<AccountStatus | ''>('');
  const [page, setPage] = useState(0);
  const accounts = useQuery({
    queryKey: ['admin', 'accounts', status, page],
    queryFn: () => accountApi.adminList({ status, page }),
    placeholderData: keepPreviousData,
  });
  const change = useMutation({
    mutationFn: ({ account, next, reason }: { account: AdminAccount; next: 'ACTIVE' | 'BLOCKED'; reason: string }) =>
      accountApi.adminChangeStatus(account.id, { status: next, reason }),
    onSuccess: (acc) => {
      queryClient.invalidateQueries({ queryKey: ['admin', 'accounts'] });
      onMessage('success', `Conta ${acc.number} agora está ${acc.status === 'BLOCKED' ? 'bloqueada' : 'ativa'}.`);
    },
    onError: (err) => onMessage('error', errorMessage(err)),
  });

  function toggle(account: AdminAccount) {
    const next = account.status === 'ACTIVE' ? 'BLOCKED' : 'ACTIVE';
    const reason = window.prompt(next === 'BLOCKED' ? 'Motivo do bloqueio:' : 'Motivo do desbloqueio:');
    if (reason && reason.trim()) {
      change.mutate({ account, next, reason: reason.trim() });
    }
  }

  return (
    <Card
      title="Contas"
      actions={
        <Select value={status} onChange={(e) => { setStatus(e.target.value as AccountStatus | ''); setPage(0); }} className="w-40" aria-label="Filtrar status">
          <option value="">Todos</option>
          <option value="ACTIVE">Ativas</option>
          <option value="BLOCKED">Bloqueadas</option>
          <option value="CLOSED">Encerradas</option>
        </Select>
      }
    >
      {accounts.isLoading && <Spinner />}
      {accounts.error && <Alert>{errorMessage(accounts.error)}</Alert>}
      {accounts.data && accounts.data.content.length === 0 && <Empty>Nenhuma conta.</Empty>}
      <ul className="divide-y divide-slate-100 dark:divide-slate-800">
        {accounts.data?.content.map((a) => (
          <li key={a.id} className="flex flex-wrap items-center justify-between gap-3 py-3">
            <div>
              <p className="text-sm font-medium">
                {a.number} · {a.ownerName}
              </p>
              <p className="text-xs text-slate-500 dark:text-slate-400">
                Saldo {money(a.balance)} · aberta em {formatDateTime(a.createdAt)}
                {a.statusReason && ` · ${a.statusReason}`}
              </p>
            </div>
            <div className="flex items-center gap-2">
              <Badge value={a.status} />
              {a.status !== 'CLOSED' && (
                <Button variant={a.status === 'ACTIVE' ? 'danger' : 'secondary'} onClick={() => toggle(a)}>
                  {a.status === 'ACTIVE' ? 'Bloquear' : 'Desbloquear'}
                </Button>
              )}
            </div>
          </li>
        ))}
      </ul>
      <Pager page={accounts.data} onChange={setPage} />
    </Card>
  );
}

function UsersAdmin() {
  const [page, setPage] = useState(0);
  const users = useQuery({
    queryKey: ['admin', 'users', page],
    queryFn: () => authApi.adminUsers(page),
    placeholderData: keepPreviousData,
  });
  return (
    <Card title="Usuários">
      {users.isLoading && <Spinner />}
      {users.error && <Alert>{errorMessage(users.error)}</Alert>}
      <ul className="divide-y divide-slate-100 dark:divide-slate-800">
        {users.data?.content.map((u) => (
          <li key={u.id} className="flex items-center justify-between py-3">
            <div>
              <p className="text-sm font-medium">{u.fullName}</p>
              <p className="text-xs text-slate-500 dark:text-slate-400">
                {u.email} · desde {formatDateTime(u.createdAt)}
              </p>
            </div>
            <Badge value={u.role} />
          </li>
        ))}
      </ul>
      <Pager page={users.data} onChange={setPage} />
    </Card>
  );
}

export function AdminPage() {
  const [message, setMessage] = useState<{ kind: 'success' | 'error'; text: string } | null>(null);
  return (
    <>
      <PageTitle title="Administração" subtitle="Acesso restrito a administradores (validado também no backend)." />
      {message && (
        <div className="mb-4">
          <Alert kind={message.kind}>{message.text}</Alert>
        </div>
      )}
      <div className="grid gap-6 lg:grid-cols-2">
        <AccountsAdmin onMessage={(kind, text) => setMessage({ kind, text })} />
        <UsersAdmin />
      </div>
    </>
  );
}
