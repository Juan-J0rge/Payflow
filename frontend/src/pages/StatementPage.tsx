import { useState } from 'react';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { Link, useParams } from 'react-router';
import { accountApi } from '../api/endpoints';
import { Alert, Card, Empty, Field, Input, PageTitle, Pager, Spinner } from '../components/ui';
import { errorMessage, formatDateTime, money, typeLabel } from '../lib/format';

/** Extrato vindo do ledger do account-service: consistência forte, com saldo após cada lançamento. */
export function StatementPage() {
  const { id = '' } = useParams();
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const [page, setPage] = useState(0);

  const account = useQuery({ queryKey: ['accounts', id], queryFn: () => accountApi.get(id) });
  const statement = useQuery({
    queryKey: ['statement', id, from, to, page],
    queryFn: () => accountApi.statement(id, { from: from || undefined, to: to || undefined, page }),
    placeholderData: keepPreviousData,
  });

  return (
    <>
      <PageTitle
        title="Extrato"
        subtitle={account.data ? `Conta ${account.data.number} · saldo atual ${money(account.data.balance)}` : undefined}
        actions={
          <Link to="/accounts" className="text-sm text-brand-600 dark:text-blue-400 hover:underline">
            ← Voltar às contas
          </Link>
        }
      />
      <Card>
        <div className="mb-4 grid max-w-md grid-cols-2 gap-3">
          <Field label="De">
            <Input type="date" value={from} onChange={(e) => { setFrom(e.target.value); setPage(0); }} />
          </Field>
          <Field label="Até">
            <Input type="date" value={to} onChange={(e) => { setTo(e.target.value); setPage(0); }} />
          </Field>
        </div>
        {statement.error && <Alert>{errorMessage(statement.error)}</Alert>}
        {statement.isLoading && <Spinner />}
        {statement.data && statement.data.content.length === 0 && <Empty>Nenhum lançamento no período.</Empty>}
        {statement.data && statement.data.content.length > 0 && (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-sm">
              <thead className="text-xs text-slate-500 dark:text-slate-400 uppercase">
                <tr>
                  <th className="py-2 pr-4">Data</th>
                  <th className="py-2 pr-4">Tipo</th>
                  <th className="py-2 pr-4">Contraparte / descrição</th>
                  <th className="py-2 pr-4 text-right">Valor</th>
                  <th className="py-2 text-right">Saldo</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                {statement.data.content.map((e) => (
                  <tr key={e.entryId}>
                    <td className="py-2 pr-4 whitespace-nowrap">{formatDateTime(e.createdAt)}</td>
                    <td className="py-2 pr-4">{typeLabel[e.type]}</td>
                    <td className="py-2 pr-4 text-slate-600 dark:text-slate-300">
                      {[e.counterpartyName, e.counterpartyAccountNumber && `conta ${e.counterpartyAccountNumber}`, e.description]
                        .filter(Boolean)
                        .join(' · ') || '—'}
                    </td>
                    <td className={`tabular py-2 pr-4 text-right font-medium ${e.direction === 'CREDIT' ? 'text-emerald-600 dark:text-emerald-400' : ''}`}>
                      {e.direction === 'CREDIT' ? '+' : '−'} {money(e.amount)}
                    </td>
                    <td className="tabular py-2 text-right">{money(e.balanceAfter)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        <Pager page={statement.data} onChange={setPage} />
      </Card>
    </>
  );
}
