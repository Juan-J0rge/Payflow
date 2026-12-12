import { money, formatDate } from '../lib/format';
import type { DashboardSummary } from '../api/types';

/**
 * Gráfico de barras de entradas x saídas por dia, desenhado em SVG puro.
 * Decisão: evitar uma biblioteca de gráficos (~100 KB+) para um único gráfico simples.
 */
export function DailyChart({ daily }: { daily: DashboardSummary['daily'] }) {
  const width = 720;
  const height = 220;
  const padding = { top: 12, right: 8, bottom: 24, left: 8 };
  const max = Math.max(1, ...daily.map((d) => Math.max(d.totalIn, d.totalOut)));
  const slot = (width - padding.left - padding.right) / Math.max(1, daily.length);
  const barWidth = Math.max(2, Math.min(14, slot / 2 - 2));
  const chartHeight = height - padding.top - padding.bottom;
  const labelEvery = Math.ceil(daily.length / 8);

  return (
    <figure>
      <svg viewBox={`0 0 ${width} ${height}`} className="h-56 w-full" role="img" aria-label="Entradas e saídas por dia">
        <line
          x1={padding.left}
          x2={width - padding.right}
          y1={height - padding.bottom}
          y2={height - padding.bottom}
          className="stroke-slate-200 dark:stroke-slate-700"
        />
        {daily.map((d, i) => {
          const x = padding.left + i * slot + slot / 2;
          const hIn = (d.totalIn / max) * chartHeight;
          const hOut = (d.totalOut / max) * chartHeight;
          const base = height - padding.bottom;
          return (
            <g key={d.date}>
              <title>{`${formatDate(d.date)} — entradas ${money(d.totalIn)}, saídas ${money(d.totalOut)}`}</title>
              <rect x={x - barWidth - 1} y={base - hIn} width={barWidth} height={hIn} rx={2} className="fill-emerald-500" />
              <rect x={x + 1} y={base - hOut} width={barWidth} height={hOut} rx={2} className="fill-rose-500" />
              {i % labelEvery === 0 && (
                <text x={x} y={height - 6} textAnchor="middle" className="fill-slate-500 dark:fill-slate-400 text-[10px]">
                  {formatDate(d.date).slice(0, 5)}
                </text>
              )}
            </g>
          );
        })}
      </svg>
      <figcaption className="mt-2 flex gap-4 text-xs text-slate-600 dark:text-slate-300">
        <span className="flex items-center gap-1">
          <span className="h-2.5 w-2.5 rounded-sm bg-emerald-500" /> Entradas
        </span>
        <span className="flex items-center gap-1">
          <span className="h-2.5 w-2.5 rounded-sm bg-rose-500" /> Saídas
        </span>
      </figcaption>
    </figure>
  );
}
