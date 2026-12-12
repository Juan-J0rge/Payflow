import { useState } from 'react';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { notificationApi } from '../api/endpoints';
import { Alert, Button, Card, Empty, PageTitle, Pager, Spinner } from '../components/ui';
import { errorMessage, formatDateTime } from '../lib/format';

export function NotificationsPage() {
  const queryClient = useQueryClient();
  const [unreadOnly, setUnreadOnly] = useState(false);
  const [page, setPage] = useState(0);

  const list = useQuery({
    queryKey: ['notifications', 'list', unreadOnly, page],
    queryFn: () => notificationApi.list({ unreadOnly, page }),
    placeholderData: keepPreviousData,
  });
  const refresh = () => queryClient.invalidateQueries({ queryKey: ['notifications'] });
  const markRead = useMutation({ mutationFn: notificationApi.markRead, onSuccess: refresh });
  const markAll = useMutation({ mutationFn: notificationApi.markAllRead, onSuccess: refresh });

  return (
    <>
      <PageTitle
        title="Notificações"
        actions={
          <div className="flex items-center gap-3">
            <label className="flex items-center gap-2 text-sm text-slate-600 dark:text-slate-300">
              <input type="checkbox" checked={unreadOnly} onChange={(e) => { setUnreadOnly(e.target.checked); setPage(0); }} />
              Só não lidas
            </label>
            <Button variant="secondary" onClick={() => markAll.mutate()} loading={markAll.isPending}>
              Marcar todas como lidas
            </Button>
          </div>
        }
      />
      <Card>
        {list.error && <Alert>{errorMessage(list.error)}</Alert>}
        {list.isLoading && <Spinner />}
        {list.data && list.data.content.length === 0 && <Empty>Nenhuma notificação.</Empty>}
        <ul className="divide-y divide-slate-100 dark:divide-slate-800">
          {list.data?.content.map((n) => (
            <li key={n.id} className="flex items-start justify-between gap-4 py-3">
              <div className="flex gap-3">
                <span className={`mt-1.5 h-2 w-2 shrink-0 rounded-full ${n.read ? 'bg-transparent' : 'bg-brand-600'}`} aria-hidden />
                <div>
                  <p className={`text-sm ${n.read ? 'text-slate-700 dark:text-slate-200' : 'font-semibold text-slate-900 dark:text-slate-100'}`}>{n.title}</p>
                  <p className="text-sm text-slate-600 dark:text-slate-300">{n.message}</p>
                  <p className="mt-0.5 text-xs text-slate-400 dark:text-slate-500">{formatDateTime(n.createdAt)}</p>
                </div>
              </div>
              {!n.read && (
                <Button variant="ghost" onClick={() => markRead.mutate(n.id)}>
                  Marcar como lida
                </Button>
              )}
            </li>
          ))}
        </ul>
        <Pager page={list.data} onChange={setPage} />
      </Card>
    </>
  );
}
