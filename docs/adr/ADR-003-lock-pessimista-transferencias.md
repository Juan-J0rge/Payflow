# ADR-003: Lock pessimista ordenado para transferências

- **Status:** Aceito
- **Data:** 2026-12-09

## Contexto

Transferências simultâneas sobre a mesma conta podem causar *lost update*: duas operações leem o mesmo saldo, ambas aprovam e o valor é debitado duas vezes contra um saldo que só cobria uma.

## Decisão

Dentro de uma transação, carregar as contas de origem e destino com `LockModeType.PESSIMISTIC_WRITE` (`SELECT ... FOR UPDATE`), **sempre em ordem crescente de id**, antes de validar o saldo. A entidade também terá `@Version` e o banco terá `CHECK (balance >= 0)` como defesas adicionais.

Alternativas consideradas: lock otimista com retry, `UPDATE` condicional atômico e isolamento `SERIALIZABLE`. Ver `docs/03-arquitetura.md`, seção 3.

## Consequências

- ✅ Comportamento previsível e fácil de explicar; conflitos na mesma conta são serializados.
- ✅ A ordenação fixa evita deadlock entre transferências A→B e B→A.
- ⚠️ Transações concorrentes na mesma conta esperam umas pelas outras; a transação deve ser curta (sem chamadas externas dentro dela).
- ⚠️ Será configurado um timeout de lock para evitar esperas indefinidas.
