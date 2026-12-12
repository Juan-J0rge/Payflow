import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router';
import { accountApi, transactionApi } from '../api/endpoints';
import { DailyChart } from '../components/DailyChart';
import { MovementList } from '../components/MovementList';
import { Alert, Card, Empty, PageTitle, Select, Spinner } from '../components/ui';
import { errorMessage, money, toInputDate } from '../lib/format';

const PERIODS = [7, 30, 90] as const;

function Stat({ label, value, tone }: { label: string; value: string; tone?: 'in' | 'out' }) {
  const color = tone === 'in' ? 'text-emerald-600 dark:text-emerald-400' : tone === 'out' ? 'text-rose-600 dark:text-rose-400' : 'text-slate-900 dark:text-slate-100';
  return (
    <div className="rounded-xl bg-white dark:bg-slate-900 p-4 shadow-sm ring-1 ring-slate-200 dark:ring-slate-800">
      <p className="text-xs font-medium tracking-wide text-slate-500 dark:text-slate-400 uppercase">{label}</p>
      <p className={`tabular mt-1 text-xl font-semibold ${color}`}>{value}</p>
    </div>
  );
}

export function DashboardPage() {
  const [days, setDays] = useState<number>(30);
  const to = new Date();
  const from = new Date();
  from.setDate(to.getDate() - (days - 1));
  const range = { from: toInputDate(from), to: toInputDate(to) };

  // Saldo vem do account-service (fonte da verdade, sempre atual).
  const accounts = useQuery({ queryKey: ['accounts'], queryFn: accountApi.list });
  // Totais e gráfico vêm do transaction-service (read model, pode ter atraso de segundos).
  const summary = useQuery({
    queryKey: ['dashboard', range],
    queryFn: () => transactionApi.dashboard(range),
  });

  const totalBalance = (accounts.data ?? [])
    .filter((a) => a.status !== 'CLOSED')
    .reduce((sum, a) => sum + a.balance, 0);

  return (
    <>
      <PageTitle
        title="Dashboard"
        subtitle="Resumo das suas movimentações"
        actions={
          <Select value={days} onChange={(e) => setDays(Number(e.target.value))} className="w-40" aria-label="Período">
            {PERIODS.map((p) => (
              <option key={p} value={p}>
                Últimos {p} dias
              </option>
            ))}
          </Select>
        }
      />

      {(accounts.error || summary.error) && (
        <div className="mb-4">
          <Alert>{errorMessage(accounts.error ?? summary.error)}</Alert>
        </div>
      )}

      <div className="mb-6 grid grid-cols-2 gap-4 lg:grid-cols-4">
        <Stat label="Saldo total" value={accounts.isLoading ? '…' : money(totalBalance)} />
        <Stat label="Entradas" value={summary.data ? money(summary.data.totalIn) : '…'} tone="in" />
        <Stat label="Saídas" value={summary.data ? money(summary.data.totalOut) : '…'} tone="out" />
        <Stat label="Transações" value={summary.data ? String(summary.data.transactionCount) : '…'} />
      </div>

      {accounts.data && accounts.data.length === 0 && (
        <div className="mb-6">
          <Alert kind="info">
            Você ainda não tem contas. <Link to="/accounts" className="font-semibold underline">Abra sua primeira conta</Link> para começar.
          </Alert>
        </div>
      )}

      <div className="grid gap-6 lg:grid-cols-3">
        <Card title="Entradas e saídas por dia" className="lg:col-span-2">
          {summary.isLoading ? <Spinner /> : summary.data && <DailyChart daily={summary.data.daily} />}
        </Card>
        <Card
          title="Últimas movimentações"
          actions={
            <Link to="/history" className="text-sm text-brand-600 dark:text-blue-400 hover:underline">
              Ver tudo
            </Link>
          }
        >
          {summary.isLoading ? (
            <Spinner />
          ) : summary.data && summary.data.recent.length > 0 ? (
            <MovementList items={summary.data.recent} />
          ) : (
            <Empty>Nenhuma movimentação ainda.</Empty>
          )}
        </Card>
      </div>
    </>
  );
}
