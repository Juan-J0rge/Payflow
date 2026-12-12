import type { ButtonHTMLAttributes, InputHTMLAttributes, ReactNode, SelectHTMLAttributes } from 'react';
import type { Page } from '../api/types';

// Componentes de interface pequenos e reutilizáveis (sem biblioteca de UI: Tailwind basta aqui).

type Variant = 'primary' | 'secondary' | 'danger' | 'ghost';

const variants: Record<Variant, string> = {
  primary: 'bg-brand-600 text-white hover:bg-brand-700 disabled:bg-brand-600/50',
  secondary: 'bg-white dark:bg-slate-900 text-slate-700 dark:text-slate-200 ring-1 ring-slate-300 dark:ring-slate-700 hover:bg-slate-50 dark:hover:bg-slate-800 disabled:opacity-50',
  danger: 'bg-red-600 text-white hover:bg-red-700 disabled:bg-red-600/50',
  ghost: 'text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 disabled:opacity-50',
};

export function Button({
  variant = 'primary',
  loading = false,
  className = '',
  children,
  disabled,
  ...props
}: ButtonHTMLAttributes<HTMLButtonElement> & { variant?: Variant; loading?: boolean }) {
  return (
    <button
      {...props}
      disabled={disabled || loading}
      className={`inline-flex items-center justify-center gap-2 rounded-lg px-4 py-2 text-sm font-medium transition-colors focus:outline-none focus-visible:ring-2 focus-visible:ring-brand-500 focus-visible:ring-offset-2 disabled:cursor-not-allowed ${variants[variant]} ${className}`}
    >
      {loading && <Spinner small />}
      {children}
    </button>
  );
}

export function Field({ label, error, hint, children }: { label: string; error?: string; hint?: string; children: ReactNode }) {
  return (
    <label className="block space-y-1">
      <span className="text-sm font-medium text-slate-700 dark:text-slate-200">{label}</span>
      {children}
      {hint && !error && <span className="block text-xs text-slate-500 dark:text-slate-400">{hint}</span>}
      {error && <span className="block text-xs text-red-600 dark:text-red-400">{error}</span>}
    </label>
  );
}

const inputClass =
  'block w-full rounded-lg border-0 bg-white dark:bg-slate-900 px-3 py-2 text-sm text-slate-900 dark:text-slate-100 ring-1 ring-slate-300 dark:ring-slate-700 placeholder:text-slate-400 dark:placeholder:text-slate-500 focus:ring-2 focus:ring-brand-500 focus:outline-none disabled:bg-slate-100 dark:disabled:bg-slate-800';

export function Input(props: InputHTMLAttributes<HTMLInputElement>) {
  return <input {...props} className={`${inputClass} ${props.className ?? ''}`} />;
}

export function Select(props: SelectHTMLAttributes<HTMLSelectElement>) {
  return <select {...props} className={`${inputClass} ${props.className ?? ''}`} />;
}

export function Card({ title, actions, children, className = '' }: { title?: string; actions?: ReactNode; children: ReactNode; className?: string }) {
  return (
    <section className={`rounded-xl bg-white dark:bg-slate-900 p-5 shadow-sm ring-1 ring-slate-200 dark:ring-slate-800 ${className}`}>
      {(title || actions) && (
        <header className="mb-4 flex flex-wrap items-center justify-between gap-2">
          {title && <h2 className="text-base font-semibold text-slate-900 dark:text-slate-100">{title}</h2>}
          {actions}
        </header>
      )}
      {children}
    </section>
  );
}

export function Alert({ kind = 'error', children }: { kind?: 'error' | 'success' | 'info'; children: ReactNode }) {
  const styles = {
    error: 'bg-red-50 dark:bg-red-500/10 text-red-800 dark:text-red-300 ring-red-200 dark:ring-red-500/30',
    success: 'bg-emerald-50 dark:bg-emerald-500/10 text-emerald-800 dark:text-emerald-300 ring-emerald-200 dark:ring-emerald-500/30',
    info: 'bg-brand-50 dark:bg-blue-500/20 text-brand-700 dark:text-blue-300 ring-brand-100 dark:ring-blue-500/30',
  }[kind];
  return (
    <div role={kind === 'error' ? 'alert' : 'status'} className={`rounded-lg px-4 py-3 text-sm ring-1 ${styles}`}>
      {children}
    </div>
  );
}

export function Spinner({ small = false }: { small?: boolean }) {
  return (
    <span
      aria-label="Carregando"
      className={`inline-block animate-spin rounded-full border-2 border-current border-t-transparent ${small ? 'h-4 w-4' : 'h-6 w-6 text-brand-600 dark:text-blue-400'}`}
    />
  );
}

export function Empty({ children }: { children: ReactNode }) {
  return <p className="py-8 text-center text-sm text-slate-500 dark:text-slate-400">{children}</p>;
}

const badgeColors: Record<string, string> = {
  ACTIVE: 'bg-emerald-100 dark:bg-emerald-500/15 text-emerald-800 dark:text-emerald-300',
  COMPLETED: 'bg-emerald-100 dark:bg-emerald-500/15 text-emerald-800 dark:text-emerald-300',
  PENDING: 'bg-amber-100 dark:bg-amber-500/15 text-amber-800 dark:text-amber-300',
  PROCESSING: 'bg-sky-100 dark:bg-sky-500/15 text-sky-800 dark:text-sky-300',
  BLOCKED: 'bg-red-100 dark:bg-red-500/15 text-red-800 dark:text-red-300',
  FAILED: 'bg-red-100 dark:bg-red-500/15 text-red-800 dark:text-red-300',
  CANCELLED: 'bg-slate-200 dark:bg-slate-700 text-slate-700 dark:text-slate-200',
  CLOSED: 'bg-slate-200 dark:bg-slate-700 text-slate-700 dark:text-slate-200',
};

export function Badge({ value, label }: { value: string; label?: string }) {
  return (
    <span className={`inline-flex rounded-full px-2 py-0.5 text-xs font-medium ${badgeColors[value] ?? 'bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-200'}`}>
      {label ?? value}
    </span>
  );
}

export function Pager<T>({ page, onChange }: { page: Page<T> | undefined; onChange: (page: number) => void }) {
  if (!page || page.totalPages <= 1) {
    return null;
  }
  return (
    <nav className="mt-4 flex items-center justify-between text-sm text-slate-600 dark:text-slate-300" aria-label="Paginação">
      <span>
        Página {page.page + 1} de {page.totalPages} · {page.totalElements} itens
      </span>
      <div className="flex gap-2">
        <Button variant="secondary" disabled={page.page === 0} onClick={() => onChange(page.page - 1)}>
          Anterior
        </Button>
        <Button variant="secondary" disabled={page.page + 1 >= page.totalPages} onClick={() => onChange(page.page + 1)}>
          Próxima
        </Button>
      </div>
    </nav>
  );
}

export function PageTitle({ title, subtitle, actions }: { title: string; subtitle?: string; actions?: ReactNode }) {
  return (
    <div className="mb-6 flex flex-wrap items-end justify-between gap-3">
      <div>
        <h1 className="text-2xl font-semibold text-slate-900 dark:text-slate-100">{title}</h1>
        {subtitle && <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">{subtitle}</p>}
      </div>
      {actions}
    </div>
  );
}
