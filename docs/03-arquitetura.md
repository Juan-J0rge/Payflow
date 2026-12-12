# PayFlow — Arquitetura

> Versão 1.0 — microsserviços (substitui a proposta de monólito modular da Fase 1; ver [ADR-004](adr/ADR-004-microsservicos.md)).

## 1. Visão geral

```mermaid
flowchart LR
    U[Navegador] -->|HTTP :3000| GW[Nginx<br/>SPA React + gateway /api]
    GW --> AUTH[auth-service :8081]
    GW --> ACC[account-service :8082]
    GW --> PAY[payment-service :8083]
    GW --> TX[transaction-service :8084]
    GW --> NOT[notification-service :8085]

    PAY -->|REST síncrono<br/>valida conta| ACC
    ACC -. JWKS .-> AUTH
    PAY -. JWKS .-> AUTH
    TX -. JWKS .-> AUTH
    NOT -. JWKS .-> AUTH

    AUTH --> DBA[(auth_db)]
    ACC --> DBB[(account_db)]
    PAY --> DBC[(payment_db)]
    TX --> DBD[(transaction_db)]
    NOT --> DBE[(notification_db)]

    AUTH --> R[(Redis)]
    TX --> R

    ACC <--> MQ[[RabbitMQ<br/>payflow.events]]
    PAY <--> MQ
    MQ --> TX
    MQ --> NOT
```

| Serviço | Responsabilidade | Banco | Publica | Consome |
|---------|------------------|-------|---------|---------|
| **auth-service** | Cadastro, login, JWT (RS256), refresh token rotativo, JWKS, usuários (admin) | `auth_db` + Redis (bloqueio de login) | — | — |
| **account-service** | Contas, saldo, **ledger de partidas dobradas**, depósitos, **transferências**, débito de pagamentos, bloqueio (admin) | `account_db` | `account.transaction.completed`, `payment.debit.processed` | `payment.debit.requested` |
| **payment-service** | Pagamentos e máquina de estados, expiração de pendentes | `payment_db` | `payment.debit.requested`, `payment.status.changed` | `payment.debit.processed` |
| **transaction-service** | Read model (CQRS): histórico com filtros e dashboard | `transaction_db` + Redis (cache) | — | ledger + status de pagamento |
| **notification-service** | Notificações internas do usuário | `notification_db` | — | ledger + status de pagamento |
| **frontend (Nginx)** | Serve o SPA e roteia `/api/**` para cada serviço | — | — | — |

Código compartilhado fica em `backend/common` (biblioteca Maven, **não** é um serviço): erros (Problem Details), segurança de resource server, contratos de eventos, topologia do RabbitMQ, outbox, utilitários de dinheiro, paginação e período.

## 2. Decisões principais

### 2.1 Fronteiras dos serviços — por que a transferência fica inteira no account-service
Uma transferência debita uma conta e credita outra. Se contas e transferências estivessem em serviços diferentes, cada uma com seu banco, precisaríamos de uma saga com compensações para algo que o PostgreSQL resolve com **uma transação ACID**. Por isso o account-service é dono de *tudo que altera saldo*: depósito, transferência e o débito do pagamento. O transaction-service **não movimenta dinheiro**; ele apenas projeta eventos para consulta.

### 2.2 Database per service
Um único servidor PostgreSQL no ambiente local, mas **um banco por serviço**. Nenhum serviço lê o banco de outro: dados de outro domínio chegam por API ou por evento. Cada serviço tem suas próprias migrations Flyway (`src/main/resources/db/migration`).

### 2.3 Gateway
O Nginx que já serve o frontend também faz o roteamento `/api/**` (tabela em [docs/04](04-contratos-e-convencoes.md)). Alternativa considerada: Spring Cloud Gateway — mais um serviço Java (~300 MB de RAM) sem ganho real aqui, já que **a autenticação é validada em cada serviço** (JWT + JWKS). No desenvolvimento, o proxy do Vite cumpre o mesmo papel.

### 2.4 Autenticação distribuída
- O auth-service assina o access token (15 min) com **RS256** e publica a chave pública em `/.well-known/jwks.json`.
- Os outros serviços são *resource servers*: baixam a chave e validam o token localmente, **sem chamar o auth-service a cada requisição**.
- Refresh token: opaco, 7 dias, guardado como hash SHA-256, **rotativo com detecção de reuso** (se um token já usado for reapresentado, todas as sessões do usuário são revogadas). Vai em cookie `HttpOnly`, `SameSite=Strict`, `Path=/api/auth`.
- O frontend guarda o access token **só em memória**.
- Bloqueio de login: 5 falhas em 15 min → `429` (contador no Redis; se o Redis cair, o login continua funcionando — *fail open* consciente, documentado).

## 3. Consistência financeira

### 3.1 Ledger + saldo materializado ([ADR-002](adr/ADR-002-ledger-e-saldo-materializado.md))
Cada operação gera uma `transaction` e lançamentos (`ledger_entries`) de débito/crédito. O saldo da conta é mantido na própria linha (`accounts.balance`, com `CHECK (balance >= 0)`) e atualizado na mesma transação dos lançamentos. Invariante testada: **saldo = soma dos créditos − soma dos débitos**.

### 3.2 Concorrência ([ADR-003](adr/ADR-003-lock-pessimista-transferencias.md))
- Transferência trava as duas contas com `SELECT ... FOR UPDATE` **sempre em ordem crescente de id** — evita deadlock entre A→B e B→A simultâneas.
- `lock_timeout = 5s` na conexão: em vez de esperar para sempre, falha com `409 CONCURRENT_UPDATE`.
- O saldo é verificado **depois** do lock (sem a janela "verifiquei, outro debitou, eu debitei").
- O `CHECK` no banco é a última linha de defesa.

### 3.3 Idempotência
- Depósitos, transferências e criação de pagamentos exigem o header `Idempotency-Key`. Repetir a mesma chave com o mesmo corpo devolve o **mesmo resultado** (sem nova movimentação); com corpo diferente, `409 IDEMPOTENCY_KEY_REUSED`. A verificação acontece depois do lock, para que duas requisições simultâneas com a mesma chave não passem ambas.
- Consumidores de eventos são idempotentes pela chave do *fato* (ex.: `payment_debits` com PK `payment_id`; `movements.event_key`; `notifications.dedup_key`) usando `INSERT ... ON CONFLICT DO NOTHING`.

## 4. Mensageria

### 4.1 Topologia
- Exchange `payflow.events` (topic) e `payflow.events.dlx` (direct).
- Cada fila tem *dead-letter* para `<fila>.dlq`.
- Topologia declarada por todos os serviços (declaração idempotente no RabbitMQ): a ordem de subida não importa.
- JSON via Jackson; o tipo é inferido do parâmetro do listener (sem nomes de classe Java no header).

### 4.2 Transactional Outbox
Problema: gravar no banco e publicar no RabbitMQ são duas operações; se o processo cair entre elas, o evento se perde (ou é publicado sem o dado ter sido gravado).

Solução: o evento é gravado na tabela `outbox_events` **na mesma transação** da mudança de negócio (`OutboxWriter`, propagação `MANDATORY` — falha se chamado fora de transação). O `OutboxRelay` lê lotes pendentes com `FOR UPDATE SKIP LOCKED` (várias instâncias não pegam o mesmo lote), publica com *publisher confirms* e só então marca como publicado.

Garantia resultante: **pelo menos uma vez** (*at-least-once*). Duplicatas são possíveis e tratadas pelos consumidores idempotentes.

### 4.3 Falhas no consumo
Retry local com backoff exponencial (4 tentativas, 1 s → 10 s). Esgotadas as tentativas, a mensagem é rejeitada sem reenfileirar e vai para a DLQ, sem bloquear as próximas. Mensagens inválidas (JSON quebrado) vão direto para a DLQ. A DLQ é inspecionada e reprocessada manualmente pela UI do RabbitMQ (reprocessamento automático ficou fora do escopo).

### 4.4 Saga do pagamento (coreografia)

```mermaid
sequenceDiagram
    actor U as Usuário
    participant P as payment-service
    participant MQ as RabbitMQ
    participant A as account-service
    participant T as transaction / notification
    U->>P: POST /payments (Idempotency-Key)
    P->>A: GET conta (REST, timeout 2–3 s)
    P-->>U: 201 PENDING
    U->>P: POST /payments/{id}/confirm
    P->>P: PENDING→PROCESSING + outbox
    P-->>U: 200 PROCESSING
    P->>MQ: payment.debit.requested
    MQ->>A: debitar (idempotente por paymentId)
    alt saldo suficiente e conta ativa
        A->>MQ: payment.debit.processed(success) + account.transaction.completed
    else
        A->>MQ: payment.debit.processed(failure, motivo)
    end
    MQ->>P: resultado
    P->>P: PROCESSING→COMPLETED ou FAILED + outbox
    P->>MQ: payment.status.changed
    MQ->>T: histórico e notificação
```

Não há compensação: o único passo que pode falhar depois de iniciado é o próprio débito, e ele é atômico no account-service. O frontend consulta o pagamento a cada 2 s enquanto ele estiver `PROCESSING`.

### 4.5 Falha de comunicação síncrona
Na criação do pagamento, o payment-service consulta o account-service **fora da transação de banco** (não segura conexão do pool esperando a rede), com timeouts curtos. Se o account-service estiver fora: `503 ACCOUNT_SERVICE_UNAVAILABLE` e nada é gravado. A validação definitiva (saldo, status da conta) é refeita no débito.

## 5. Read model e cache

- O transaction-service tem **consistência eventual**: uma operação pode levar alguns segundos para aparecer no histórico. O **saldo** exibido vem sempre do account-service (consistência forte), e o extrato por conta (`/api/accounts/{id}/statement`) também vem do ledger.
- Dashboard em cache Redis (*cache-aside*, TTL 5 min). Invalidação por **contador de geração** por usuário (`dashboard:gen:{userId}`), incrementado após cada projeção. Evita `KEYS`/`SCAN` e não serve dado antigo mesmo com corrida entre leitura e invalidação. Redis fora do ar → cálculo direto no banco.
- Agrupamento diário feito no **fuso do usuário** (`AT TIME ZONE`), recebido do navegador.

## 6. Tratamento de erros

Todos os serviços respondem erros no formato **RFC 9457 (Problem Details)** com a propriedade `code` (estável, para o frontend tratar) e, em validação, `errors` por campo. Erros inesperados viram `500` genérico (o detalhe fica no log, nunca na resposta).

## 7. Testes

| Tipo | Ferramentas | Exemplos |
|------|-------------|----------|
| Unitário (`*Test`) | JUnit 5, Mockito, AssertJ | regras de transferência, máquina de estados do pagamento, projeção, cache, rotação de refresh token |
| Integração (`*IT`) | Spring Boot Test, Testcontainers (PostgreSQL, Redis, RabbitMQ), MockMvc | 10 transferências paralelas de R$ 80 numa conta com R$ 100 → só 1 passa; transferências cruzadas A↔B sem deadlock; idempotência; fluxo de login/refresh/reuso; saga de pagamento; DLQ |

Os ITs exigem Docker. Neles o relay da outbox e os listeners são desligados quando o teste chama os serviços diretamente.

## 8. Limitações conhecidas

- Sem service discovery nem circuit breaker (Resilience4j): com um único host e timeouts curtos, não se justificam aqui.
- Sem tracing distribuído (OpenTelemetry). Logs por serviço via `docker compose logs`.
- Reprocessamento de DLQ é manual.
- Notificações por *polling* (15 s), não WebSocket/SSE.
- Spring Boot 3.5.x: escolhido por estabilidade de API. Planejar migração para a linha 4.x.
