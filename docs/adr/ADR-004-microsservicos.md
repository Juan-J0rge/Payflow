# ADR-004: Microsserviços por domínio

- **Status:** Aceito (substitui o [ADR-001](ADR-001-monolito-modular.md))
- **Data:** 2026-12-10

## Contexto

O requisito do projeto passou a exigir explicitamente uma arquitetura de microsserviços separados por domínio, com comunicação síncrona (REST) e assíncrona (RabbitMQ), em vez de um monólito modular. O objetivo é educacional e de portfólio: demonstrar os padrões que essa escolha exige.

## Decisão

Cinco serviços Spring Boot, cada um com seu banco: `auth`, `account`, `payment`, `transaction` (read model) e `notification`. Regras que guiaram as fronteiras:

1. **Tudo que altera saldo fica no account-service** (depósito, transferência, débito de pagamento), para que essas operações sejam ACID numa única transação do PostgreSQL.
2. Comunicação entre domínios por **eventos** sempre que o chamador não precisa da resposta na hora; REST síncrono só onde a resposta é necessária (payment → account, para validar a conta ao criar o pagamento).
3. Publicação confiável com **Transactional Outbox**; consumidores **idempotentes**; **DLQ** por fila.
4. Autenticação stateless com **JWT RS256 + JWKS**; cada serviço valida o token sozinho.
5. Nginx como gateway (sem Spring Cloud Gateway).

## Consequências

- ✅ Serviços com deploy e escala independentes; falha do notification ou do transaction não impede transferências nem pagamentos.
- ✅ Demonstra outbox, saga por coreografia, CQRS, idempotência e DLQ.
- ⚠️ Consistência eventual no histórico, no dashboard e nas notificações (segundos).
- ⚠️ Mais peças para operar: 5 serviços + PostgreSQL + Redis + RabbitMQ. O ambiente local exige ~4 GB de RAM livres.
- ⚠️ Depuração distribuída mais difícil (sem tracing nesta versão).
