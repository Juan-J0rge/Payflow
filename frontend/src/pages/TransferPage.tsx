import { useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { newIdempotencyKey } from '../api/client';
import { accountApi } from '../api/endpoints';
import type { AccountLookup, TransactionReceipt } from '../api/types';
import { Alert, Button, Card, Field, Input, PageTitle, Select } from '../components/ui';
import { errorMessage, formatDateTime, money, parseAmount } from '../lib/format';

type Step = 'form' | 'confirm' | 'done';

/**
 * Transferência em 3 passos: preencher → conferir destinatário (nome mascarado) → comprovante.
 * O passo de confirmação existe para o usuário verificar QUEM vai receber antes de enviar.
 */
export function TransferPage() {
  const queryClient = useQueryClient();
  const accounts = useQuery({ queryKey: ['accounts'], queryFn: accountApi.list });
  const active = (accounts.data ?? []).filter((a) => a.status === 'ACTIVE');

  const [step, setStep] = useState<Step>('form');
  const [sourceId, setSourceId] = useState('');
  const [destination, setDestination] = useState('');
  const [amountText, setAmountText] = useState('');
  const [description, setDescription] = useState('');
  const [recipient, setRecipient] = useState<AccountLookup | null>(null);
  const [receipt, setReceipt] = useState<TransactionReceipt | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [lookingUp, setLookingUp] = useState(false);
  // Uma chave por transferência: reenvios (duplo clique, timeout + nova tentativa) não duplicam o débito.
  const [idemKey, setIdemKey] = useState(newIdempotencyKey);

  const source = active.find((a) => a.id === (sourceId || active[0]?.id));
  const amount = parseAmount(amountText);

  const transfer = useMutation({
    mutationFn: () =>
      accountApi.transfer(
        {
          sourceAccountId: source!.id,
          destinationAccountNumber: destination.trim(),
          amount: amount!,
          description: description || undefined,
        },
        idemKey,
      ),
    onSuccess: (r) => {
      setReceipt(r);
      setStep('done');
      queryClient.invalidateQueries({ queryKey: ['accounts'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard'] });
    },
    onError: (err) => setError(errorMessage(err)),
  });

  async function onReview(e: FormEvent) {
    e.preventDefault();
    setError(null);
    if (!source) return setError('Você precisa de uma conta ativa para transferir.');
    if (amount === null) return setError('Informe um valor válido, maior que zero e com até 2 casas decimais.');
    if (amount > source.balance) return setError(`Saldo insuficiente. Disponível: ${money(source.balance)}.`);
    if (destination.trim() === source.number) return setError('A conta de destino deve ser diferente da de origem.');
    setLookingUp(true);
    try {
      const found = await accountApi.lookup(destination.trim());
      if (found.status !== 'ACTIVE') {
        setError('A conta de destino não está ativa.');
        return;
      }
      setRecipient(found);
      setStep('confirm');
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setLookingUp(false);
    }
  }

  function reset() {
    setStep('form');
    setDestination('');
    setAmountText('');
    setDescription('');
    setRecipient(null);
    setReceipt(null);
    setError(null);
    setIdemKey(newIdempotencyKey());
  }

  return (
    <>
      <PageTitle title="Transferir" subtitle="Transferências entre contas do PayFlow são instantâneas." />
      <Card className="max-w-xl">
        {error && (
          <div className="mb-4">
            <Alert>{error}</Alert>
          </div>
        )}

        {step === 'form' && (
          <form onSubmit={onReview} className="space-y-4">
            <Field label="Conta de origem">
              <Select value={source?.id ?? ''} onChange={(e) => setSourceId(e.target.value)} disabled={active.length === 0}>
                {active.length === 0 && <option value="">Nenhuma conta ativa</option>}
                {active.map((a) => (
                  <option key={a.id} value={a.id}>
                    {a.number} — saldo {money(a.balance)}
                  </option>
                ))}
              </Select>
            </Field>
            <Field label="Número da conta de destino">
              <Input inputMode="numeric" placeholder="00010002" value={destination} onChange={(e) => setDestination(e.target.value)} />
            </Field>
            <Field label="Valor (R$)" hint="Limite por transferência: R$ 10.000,00">
              <Input inputMode="decimal" placeholder="50,00" value={amountText} onChange={(e) => setAmountText(e.target.value)} />
            </Field>
            <Field label="Descrição (opcional)">
              <Input maxLength={140} value={description} onChange={(e) => setDescription(e.target.value)} />
            </Field>
            <Button type="submit" loading={lookingUp} disabled={active.length === 0}>
              Continuar
            </Button>
          </form>
        )}

        {step === 'confirm' && recipient && source && (
          <div className="space-y-4">
            <h2 className="font-semibold">Confira os dados</h2>
            <dl className="grid grid-cols-[auto_1fr] gap-x-6 gap-y-2 text-sm">
              <dt className="text-slate-500 dark:text-slate-400">De</dt>
              <dd>Conta {source.number}</dd>
              <dt className="text-slate-500 dark:text-slate-400">Para</dt>
              <dd>
                {recipient.ownerName} · agência {recipient.branch} · conta {recipient.number}
              </dd>
              <dt className="text-slate-500 dark:text-slate-400">Valor</dt>
              <dd className="tabular font-semibold">{money(amount)}</dd>
              {description && (
                <>
                  <dt className="text-slate-500 dark:text-slate-400">Descrição</dt>
                  <dd>{description}</dd>
                </>
              )}
            </dl>
            <div className="flex gap-2">
              <Button onClick={() => transfer.mutate()} loading={transfer.isPending}>
                Confirmar transferência
              </Button>
              <Button variant="secondary" onClick={() => setStep('form')} disabled={transfer.isPending}>
                Voltar
              </Button>
            </div>
          </div>
        )}

        {step === 'done' && receipt && (
          <div className="space-y-4">
            <Alert kind="success">Transferência realizada com sucesso.</Alert>
            <dl className="grid grid-cols-[auto_1fr] gap-x-6 gap-y-2 text-sm">
              <dt className="text-slate-500 dark:text-slate-400">Comprovante</dt>
              <dd className="font-mono text-xs">{receipt.transactionId}</dd>
              <dt className="text-slate-500 dark:text-slate-400">Data</dt>
              <dd>{formatDateTime(receipt.createdAt)}</dd>
              <dt className="text-slate-500 dark:text-slate-400">Para</dt>
              <dd>
                {receipt.counterpartyName} · conta {receipt.destinationAccountNumber}
              </dd>
              <dt className="text-slate-500 dark:text-slate-400">Valor</dt>
              <dd className="tabular font-semibold">{money(receipt.amount)}</dd>
              <dt className="text-slate-500 dark:text-slate-400">Saldo após</dt>
              <dd className="tabular">{money(receipt.balanceAfter)}</dd>
            </dl>
            <Button onClick={reset}>Nova transferência</Button>
          </div>
        )}
      </Card>
    </>
  );
}
