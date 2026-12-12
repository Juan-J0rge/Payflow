import { useQuery } from '@tanstack/react-query';
import { NavLink, Outlet, useNavigate } from 'react-router';
import { notificationApi } from '../api/endpoints';
import { useAuth } from '../auth/AuthContext';
import { ThemeToggle } from '../theme/ThemeToggle';

const links = [
  { to: '/', label: 'Dashboard', end: true },
  { to: '/accounts', label: 'Contas' },
  { to: '/transfer', label: 'Transferir' },
  { to: '/payments', label: 'Pagamentos' },
  { to: '/history', label: 'Histórico' },
];

function NotificationBell() {
  // Polling simples a cada 15 s. Alternativas (WebSocket/SSE) ficaram fora do escopo — ver docs/03.
  const { data: count = 0 } = useQuery({
    queryKey: ['notifications', 'unread-count'],
    queryFn: notificationApi.unreadCount,
    refetchInterval: 15_000,
  });
  return (
    <NavLink
      to="/notifications"
      className="relative rounded-lg p-2 text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800"
      aria-label={`Notificações: ${count} não lida(s)`}
    >
      <svg viewBox="0 0 24 24" className="h-5 w-5" fill="none" stroke="currentColor" strokeWidth={2} aria-hidden>
        <path d="M18 8a6 6 0 1 0-12 0c0 7-3 9-3 9h18s-3-2-3-9" />
        <path d="M13.73 21a2 2 0 0 1-3.46 0" />
      </svg>
      {count > 0 && (
        <span className="absolute -top-0.5 -right-0.5 min-w-5 rounded-full bg-red-600 px-1 text-center text-[10px] leading-5 font-semibold text-white">
          {count > 99 ? '99+' : count}
        </span>
      )}
    </NavLink>
  );
}

export function Layout() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const navClass = ({ isActive }: { isActive: boolean }) =>
    `rounded-lg px-3 py-2 text-sm font-medium ${isActive ? 'bg-brand-50 dark:bg-blue-500/20 text-brand-700 dark:text-blue-300' : 'text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800'}`;

  return (
    <div className="min-h-screen">
      <header className="border-b border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900">
        <div className="mx-auto flex max-w-6xl flex-wrap items-center gap-2 px-4 py-3">
          <span className="mr-4 text-lg font-bold text-brand-700 dark:text-blue-300">PayFlow</span>
          <nav className="flex flex-1 flex-wrap gap-1" aria-label="Principal">
            {links.map((l) => (
              <NavLink key={l.to} to={l.to} end={l.end} className={navClass}>
                {l.label}
              </NavLink>
            ))}
            {user?.role === 'ADMIN' && (
              <NavLink to="/admin" className={navClass}>
                Admin
              </NavLink>
            )}
          </nav>
          <ThemeToggle />
          <NotificationBell />
          <span className="hidden text-sm text-slate-600 dark:text-slate-300 sm:inline">{user?.fullName}</span>
          <button
            className="rounded-lg px-3 py-2 text-sm text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800"
            onClick={async () => {
              await logout();
              navigate('/login');
            }}
          >
            Sair
          </button>
        </div>
      </header>
      <div className="bg-amber-50 dark:bg-amber-500/10 py-1 text-center text-xs text-amber-800 dark:text-amber-300">
        Ambiente educacional — todos os valores são simulados. Não use dados reais.
      </div>
      <main className="mx-auto max-w-6xl px-4 py-8">
        <Outlet />
      </main>
    </div>
  );
}
