# ADR-001: Monólito modular

- **Status:** Substituído pelo [ADR-004](ADR-004-microsservicos.md) (2026-12-10)
- **Data:** 2026-12-09

## Contexto

O PayFlow tem domínios distintos (usuários, contas, transações, pagamentos, notificações), mas operações como a transferência precisam alterar várias contas de forma atômica. O projeto tem um único desenvolvedor e não há requisito de escala independente por domínio.

## Decisão

Construir um único aplicativo Spring Boot, organizado em pacotes por módulo (`users`, `accounts`, `transactions`, `payments`, `notifications`, `security`, `shared`). Módulos se comunicam apenas por serviços públicos ou eventos; nenhum módulo acessa o repositório ou a entidade de outro. A regra será verificada por testes de arquitetura.

## Consequências

- ✅ Transações ACID do PostgreSQL resolvem a consistência das transferências sem sagas.
- ✅ Um único deploy, mais simples de operar e de depurar.
- ✅ Fronteiras explícitas permitem extrair `notifications` para um serviço separado no futuro.
- ⚠️ Exige disciplina: sem o teste de arquitetura, as fronteiras tendem a se degradar.
- ⚠️ Todos os módulos escalam juntos (irrelevante no porte atual).
