import { useState, type FormEvent } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router';
import { useAuth } from '../auth/AuthContext';
import { Alert, Button, Field, Input } from '../components/ui';
import { errorMessage } from '../lib/format';
import { ThemeToggle } from '../theme/ThemeToggle';

export function AuthShell({ title, children }: { title: string; children: React.ReactNode }) {
  return (
    <div className="relative flex min-h-screen items-center justify-center px-4">
      <div className="absolute top-4 right-4">
        <ThemeToggle />
      </div>
      <div className="w-full max-w-sm">
        <p className="mb-2 text-center text-2xl font-bold text-brand-700 dark:text-blue-300">PayFlow</p>
        <h1 className="mb-6 text-center text-lg font-semibold text-slate-800 dark:text-slate-100">{title}</h1>
        <div className="rounded-xl bg-white dark:bg-slate-900 p-6 shadow-sm ring-1 ring-slate-200 dark:ring-slate-800">{children}</div>
        <p className="mt-4 text-center text-xs text-slate-500 dark:text-slate-400">Projeto educacional — valores fictícios.</p>
      </div>
    </div>
  );
}

export function LoginPage() {
  const { user, login } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const registered = (location.state as { registered?: boolean } | null)?.registered;

  if (user) {
    return <Navigate to="/" replace />;
  }

  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    setError(null);
    setSubmitting(true);
    try {
      await login(email, password);
      const from = (location.state as { from?: string } | null)?.from ?? '/';
      navigate(from, { replace: true });
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <AuthShell title="Entrar na sua conta">
      <form onSubmit={onSubmit} className="space-y-4" noValidate>
        {registered && <Alert kind="success">Cadastro realizado! Faça login para continuar.</Alert>}
        {error && <Alert>{error}</Alert>}
        <Field label="E-mail">
          <Input type="email" autoComplete="email" required value={email} onChange={(e) => setEmail(e.target.value)} />
        </Field>
        <Field label="Senha">
          <Input
            type="password"
            autoComplete="current-password"
            required
            value={password}
            onChange={(e) => setPassword(e.target.value)}
          />
        </Field>
        <Button type="submit" className="w-full" loading={submitting}>
          Entrar
        </Button>
        <p className="text-center text-sm text-slate-600 dark:text-slate-300">
          Não tem conta?{' '}
          <Link to="/register" className="font-medium text-brand-600 dark:text-blue-400 hover:underline">
            Cadastre-se
          </Link>
        </p>
      </form>
    </AuthShell>
  );
}
