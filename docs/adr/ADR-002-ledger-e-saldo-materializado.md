# ADR-002: Ledger de partidas dobradas com saldo materializado

- **Status:** Aceito
- **Data:** 2026-12-09

## Contexto

O sistema precisa exibir saldo rapidamente, gerar extratos por conta e garantir que nenhum valor seja criado ou perdido em transferências.

## Decisão

- Cada operação gera um registro em `transactions` e um ou dois `ledger_entries` (DEBIT/CREDIT) imutáveis.
- O saldo atual também é mantido em `accounts.balance` (`NUMERIC(19,2)`, `CHECK >= 0`) e atualizado na mesma transação.
- Valores monetários usam `BigDecimal` com escala 2 e arredondamento `HALF_EVEN`.

## Consequências

- ✅ Extrato é uma consulta simples e indexada.
- ✅ Invariante testável: `balance = Σ créditos − Σ débitos` para toda conta.
- ✅ Auditoria completa; nada é editado ou apagado.
- ⚠️ Duas fontes de verdade (saldo e ledger) precisam ser atualizadas juntas; isso é garantido pela transação e verificado por testes.
