import { useState } from 'react';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { accountApi, transactionApi, type HistoryFilters } from '../api/endpoints';
import type { MovementDirection, MovementStatus, TransactionType } from '../api/types';
import { MovementList } from '../components/MovementList';
import { Alert, Button, Card, Empty, Field, Input, PageTitle, Pager, Select, Spinner } from '../components/ui';
import { errorMessage, movementStatusLabel, typeLabel } from '../lib/format';

const initial: HistoryFilters = { from: '', to: '', type: '', direction: '', status: '', accountId: '', sort: 'occurredAt,desc', page: 0 };

export function HistoryPage() {
  const [filters, setFilters] = useState<HistoryFilters>(initial);
  const accounts = useQuery({ queryKey: ['accounts'], queryFn: accountApi.list });
  const history = useQuery({
    queryKey: ['history', filters],
    queryFn: () => transactionApi.search(filters),
    placeholderData: keepPreviousData,
  });

  // Qualquer mudança de filtro volta para a primeira página.
  const update = (patch: Partial<HistoryFilters>) => setFilters((f) => ({ ...f, ...patch, page: 0 }));

  return (
    <>
      <PageTitle
        title="Histórico"
        subtitle="Movimentações de todas as suas contas. Pode levar alguns segundos para uma operação aparecer aqui."
      />
      <Card>
        <div className="mb-4 grid gap-3 sm:grid-cols-3 lg:grid-cols-7">
          <Field label="De">
            <Input type="date" value={filters.from} onChange={(e) => update({ from: e.target.value })} />
          </Field>
          <Field label="Até">
            <Input type="date" value={filters.to} onChange={(e) => update({ to: e.target.value })} />
          </Field>
          <Field label="Tipo">
            <Select value={filters.type} onChange={(e) => update({ type: e.target.value as TransactionType | '' })}>
              <option value="">Todos</option>
              {(Object.keys(typeLabel) as TransactionType[]).map((t) => (
                <option key={t} value={t}>{typeLabel[t]}</option>
              ))}
            </Select>
          </Field>
          <Field label="Direção">
            <Select value={filters.direction} onChange={(e) => update({ direction: e.target.value as MovementDirection | '' })}>
              <option value="">Todas</option>
              <option value="IN">Entradas</option>
              <option value="OUT">Saídas</option>
            </Select>
          </Field>
          <Field label="Status">
            <Select value={filters.status} onChange={(e) => update({ status: e.target.value as MovementStatus | '' })}>
              <option value="">Todos</option>
              {(Object.keys(movementStatusLabel) as MovementStatus[]).map((s) => (
                <option key={s} value={s}>{movementStatusLabel[s]}</option>
              ))}
            </Select>
          </Field>
          <Field label="Conta">
            <Select value={filters.accountId} onChange={(e) => update({ accountId: e.target.value })}>
              <option value="">Todas</option>
              {accounts.data?.map((a) => (
                <option key={a.id} value={a.id}>{a.number}</option>
              ))}
            </Select>
          </Field>
          <Field label="Ordenar">
            <Select value={filters.sort} onChange={(e) => update({ sort: e.target.value })}>
              <option value="occurredAt,desc">Mais recentes</option>
              <option value="occurredAt,asc">Mais antigas</option>
              <option value="amount,desc">Maior valor</option>
              <option value="amount,asc">Menor valor</option>
            </Select>
          </Field>
        </div>
        <div className="mb-2 flex justify-between text-xs text-slate-500 dark:text-slate-400">
          <span>Sem datas, mostra os últimos 30 dias (máximo de 366 dias por consulta).</span>
          <Button variant="ghost" onClick={() => setFilters(initial)}>Limpar filtros</Button>
        </div>
        {history.error && <Alert>{errorMessage(history.error)}</Alert>}
        {history.isLoading && <Spinner />}
        {history.data && history.data.content.length === 0 && <Empty>Nenhuma movimentação encontrada.</Empty>}
        {history.data && history.data.content.length > 0 && <MovementList items={history.data.content} />}
        <Pager page={history.data} onChange={(page) => setFilters((f) => ({ ...f, page }))} />
      </Card>
    </>
  );
}
