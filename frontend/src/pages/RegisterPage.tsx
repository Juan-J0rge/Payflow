import { useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router';
import { AxiosError } from 'axios';
import { authApi } from '../api/endpoints';
import type { ProblemDetail } from '../api/types';
import { Alert, Button, Field, Input } from '../components/ui';
import { errorMessage } from '../lib/format';
import { AuthShell } from './LoginPage';

const PASSWORD_RULE = /^(?=.*[A-Za-z])(?=.*\d).{8,72}$/;

export function RegisterPage() {
  const navigate = useNavigate();
  const [form, setForm] = useState({ fullName: '', email: '', password: '', confirm: '' });
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const set = (key: keyof typeof form) => (e: React.ChangeEvent<HTMLInputElement>) =>
    setForm((f) => ({ ...f, [key]: e.target.value }));

  // Validação no navegador só melhora a experiência; o backend valida tudo de novo.
  function validate(): Record<string, string> {
    const errs: Record<string, string> = {};
    if (form.fullName.trim().length < 3) errs.fullName = 'Informe seu nome completo.';
    if (!/^\S+@\S+\.\S+$/.test(form.email)) errs.email = 'E-mail inválido.';
    if (!PASSWORD_RULE.test(form.password)) errs.password = 'De 8 a 72 caracteres, com letra e número.';
    if (form.confirm !== form.password) errs.confirm = 'As senhas não conferem.';
    return errs;
  }

  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    setError(null);
    const errs = validate();
    setFieldErrors(errs);
    if (Object.keys(errs).length > 0) return;
    setSubmitting(true);
    try {
      await authApi.register({ fullName: form.fullName.trim(), email: form.email.trim(), password: form.password });
      navigate('/login', { state: { registered: true } });
    } catch (err) {
      const problem = err instanceof AxiosError ? (err.response?.data as ProblemDetail | undefined) : undefined;
      if (problem?.errors) setFieldErrors(problem.errors);
      setError(errorMessage(err));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <AuthShell title="Criar conta">
      <form onSubmit={onSubmit} className="space-y-4" noValidate>
        {error && <Alert>{error}</Alert>}
        <Field label="Nome completo" error={fieldErrors.fullName}>
          <Input autoComplete="name" value={form.fullName} onChange={set('fullName')} />
        </Field>
        <Field label="E-mail" error={fieldErrors.email}>
          <Input type="email" autoComplete="email" value={form.email} onChange={set('email')} />
        </Field>
        <Field label="Senha" error={fieldErrors.password} hint="Mínimo de 8 caracteres, com letra e número.">
          <Input type="password" autoComplete="new-password" value={form.password} onChange={set('password')} />
        </Field>
        <Field label="Confirmar senha" error={fieldErrors.confirm}>
          <Input type="password" autoComplete="new-password" value={form.confirm} onChange={set('confirm')} />
        </Field>
        <Button type="submit" className="w-full" loading={submitting}>
          Cadastrar
        </Button>
        <p className="text-center text-sm text-slate-600 dark:text-slate-300">
          Já tem conta?{' '}
          <Link to="/login" className="font-medium text-brand-600 dark:text-blue-400 hover:underline">
            Entrar
          </Link>
        </p>
      </form>
    </AuthShell>
  );
}
