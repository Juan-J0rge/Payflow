import type { Movement } from '../api/types';
import { formatDateTime, money, movementStatusLabel, typeLabel } from '../lib/format';
import { Badge } from './ui';

export function MovementList({ items }: { items: Movement[] }) {
  return (
    <ul className="divide-y divide-slate-100 dark:divide-slate-800">
      {items.map((m) => (
        <li key={m.id} className="flex items-center justify-between gap-4 py-3">
          <div className="min-w-0">
            <p className="truncate text-sm font-medium text-slate-900 dark:text-slate-100">
              {typeLabel[m.type]}
              {m.counterpartyName && <span className="font-normal text-slate-500 dark:text-slate-400"> · {m.counterpartyName}</span>}
            </p>
            <p className="text-xs text-slate-500 dark:text-slate-400">
              {formatDateTime(m.occurredAt)}
              {m.accountNumber && ` · conta ${m.accountNumber}`}
              {m.description && ` · ${m.description}`}
            </p>
          </div>
          <div className="flex shrink-0 flex-col items-end gap-1">
            <span
              className={`tabular text-sm font-semibold ${
                m.status !== 'COMPLETED' ? 'text-slate-400 dark:text-slate-500 line-through' : m.direction === 'IN' ? 'text-emerald-600 dark:text-emerald-400' : 'text-slate-900 dark:text-slate-100'
              }`}
            >
              {m.direction === 'IN' ? '+' : '−'} {money(m.amount)}
            </span>
            {m.status !== 'COMPLETED' && <Badge value={m.status} label={movementStatusLabel[m.status]} />}
          </div>
        </li>
      ))}
    </ul>
  );
}
