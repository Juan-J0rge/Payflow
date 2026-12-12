# PayFlow — Contratos entre serviços e convenções

Este documento é a **especificação de integração**: portas, rotas, formatos JSON, eventos e convenções de código que todos os serviços e o frontend seguem.

## 1. Serviços

| Serviço | Porta | Banco | Pacote raiz | Responsabilidade |
|---------|-------|-------|-------------|------------------|
| auth-service | 8081 | `auth_db` | `com.payflow.auth` | Usuários, papéis, login, emissão de JWT (RS256), refresh tokens, JWKS, bloqueio de login (Redis) |
| account-service | 8082 | `account_db` | `com.payflow.accounts` | Contas, saldo, **ledger**, depósitos, transferências, débito de pagamentos, extrato, administração de contas |
| payment-service | 8083 | `payment_db` | `com.payflow.payments` | Pagamentos, máquina de estados, histórico de status, expiração |
| transaction-service | 8084 | `transaction_db` | `com.payflow.transactions` | Histórico unificado (read model / CQRS) e dashboard com cache Redis |
| notification-service | 8085 | `notification_db` | `com.payflow.notifications` | Notificações geradas a partir de eventos |
| frontend (Nginx) | 3000→80 | — | — | SPA React + **gateway de borda** (reverse proxy para `/api/**`) |

Infra: PostgreSQL 17 (5432, uma instância com um banco por serviço), Redis 7 (6379), RabbitMQ 3.13 (5672; painel 15672).

### Roteamento no gateway (Nginx) e no proxy do Vite

| Prefixo | Destino |
|---------|---------|
| `/api/auth/`, `/api/users/`, `/api/admin/users` | auth-service |
| `/api/accounts`, `/api/transfers`, `/api/admin/accounts` | account-service |
| `/api/payments` | payment-service |
| `/api/transactions`, `/api/dashboard` | transaction-service |
| `/api/notifications` | notification-service |

## 2. Autenticação

- O auth-service assina o **access token** (JWT RS256, 15 min). Claims: `sub` (UUID do usuário), `email`, `name`, `roles` (ex.: `["USER"]`), `iss = payflow-auth-service`, `iat`, `exp`. Header `kid`.
- Chave pública em `GET /.well-known/jwks.json` (auth-service). Os demais serviços validam o token com `spring.security.oauth2.resourceserver.jwt.jwk-set-uri` (configuração comum: `com.payflow.common.security.ResourceServerSecurityConfig`).
- **Refresh token**: valor opaco aleatório, válido por 7 dias, guardado no banco só como hash SHA-256 e rotacionado a cada uso. Ele vai em um cookie `payflow_refresh` com `HttpOnly`, `SameSite=Strict` e `Path=/api/auth`. O `Secure` é configurável e fica desligado em ambiente local.
- **Detecção de reuso**: se um refresh token já revogado for apresentado, todos os refresh tokens daquele usuário são revogados.
- Nos controllers: `@AuthenticationPrincipal Jwt jwt` → `AuthUser.from(jwt)`.

## 3. Formatos comuns

- Valores monetários: número JSON com até 2 casas (`BigDecimal` no Java, `NUMERIC(19,2)` no banco). Mínimo `0.01`.
- Datas e horas: ISO-8601 em UTC (`2026-12-10T14:03:00Z`). Filtros de período usam `LocalDate` (`yyyy-MM-dd`) e um parâmetro `zone` (IANA, padrão `UTC`).
- Página: `{ "content": [...], "page": 0, "size": 20, "totalElements": 42, "totalPages": 3 }` (`com.payflow.common.web.PageResponse`). `size` padrão 20, máximo 100.
- Erro (RFC 9457): `{ "type": "about:blank", "title": "...", "status": 422, "detail": "mensagem legível", "code": "INSUFFICIENT_FUNDS", "errors": { "campo": "mensagem" } }`. O campo `errors` só aparece em erros de validação.
- Operações financeiras exigem o header **`Idempotency-Key`** (1–64 caracteres). Repetir a mesma chave devolve o resultado original. Reusar a chave com dados diferentes gera `422 IDEMPOTENCY_KEY_REUSED`.

## 4. APIs REST

### auth-service (8081)

| Método | Rota | Auth | Corpo → Resposta |
|--------|------|------|------------------|
| POST | `/api/auth/register` | público | `{fullName, email, password}` → `201 UserResponse` |
| POST | `/api/auth/login` | público | `{email, password}` → `200 TokenResponse` + cookie |
| POST | `/api/auth/refresh` | cookie | — → `200 TokenResponse` + novo cookie; `401 INVALID_REFRESH_TOKEN` |
| POST | `/api/auth/logout` | cookie | — → `204`, apaga o cookie |
| GET | `/api/users/me` | USER | → `UserResponse` |
| GET | `/api/admin/users?page&size` | ADMIN | → `PageResponse<UserResponse>` |
| GET | `/.well-known/jwks.json` | público | JWK Set |

- `UserResponse`: `{id, fullName, email, role, createdAt}`
- `TokenResponse`: `{accessToken, tokenType: "Bearer", expiresIn: 900, user: UserResponse}`
- Regras: e-mail único e normalizado em minúsculas (`409 EMAIL_ALREADY_REGISTERED`). Senha de 8 a 72 caracteres, com letra e número. Login inválido → `401 INVALID_CREDENTIALS`. Após 5 falhas em 15 minutos → `429 LOGIN_TEMPORARILY_BLOCKED`.

### account-service (8082)

| Método | Rota | Auth | Corpo → Resposta |
|--------|------|------|------------------|
| POST | `/api/accounts` | USER | — → `201 AccountResponse` |
| GET | `/api/accounts` | USER | → `AccountResponse[]` |
| GET | `/api/accounts/{id}` | USER (dono) | → `AccountResponse` |
| GET | `/api/accounts/lookup?number=` | USER | → `{number, branch, ownerName, status}` (nome mascarado, ex.: "Maria S.") |
| POST | `/api/accounts/{id}/deposits` | USER (dono) + Idempotency-Key | `{amount, description?}` → `201 TransactionReceipt` |
| POST | `/api/accounts/{id}/close` | USER (dono) | → `AccountResponse` |
| GET | `/api/accounts/{id}/statement?from&to&zone&page&size` | USER (dono) | → `PageResponse<StatementEntry>` |
| POST | `/api/transfers` | USER + Idempotency-Key | `{sourceAccountId, destinationAccountNumber, amount, description?}` → `201 TransactionReceipt` |
| GET | `/api/transfers/{id}` | USER (participante) | → `TransactionReceipt` |
| GET | `/api/admin/accounts?status&page&size` | ADMIN | → `PageResponse<AdminAccountResponse>` |
| PATCH | `/api/admin/accounts/{id}/status` | ADMIN | `{status: "ACTIVE"\|"BLOCKED", reason}` → `AdminAccountResponse` |

- `AccountResponse`: `{id, branch, number, ownerName, balance, status, statusReason, createdAt}`
- `AdminAccountResponse`: `AccountResponse` + `userId`
- `TransactionReceipt`: `{transactionId, type, amount, description, sourceAccountNumber, destinationAccountNumber, counterpartyName, balanceAfter, createdAt}`. O campo `balanceAfter` traz o saldo da conta do solicitante e vem `null` quando o solicitante não é o dono da conta debitada/creditada.
- `StatementEntry`: `{entryId, transactionId, type, direction: "DEBIT"|"CREDIT", amount, balanceAfter, counterpartyAccountNumber, counterpartyName, description, createdAt}`
- Códigos de erro: `ACCOUNT_NOT_FOUND`, `ACCOUNT_LIMIT_REACHED`, `ACCOUNT_NOT_ACTIVE`, `DESTINATION_NOT_FOUND`, `SAME_ACCOUNT`, `INSUFFICIENT_FUNDS`, `AMOUNT_LIMIT_EXCEEDED`, `ACCOUNT_HAS_BALANCE`, `INVALID_STATUS`.

### payment-service (8083)

| Método | Rota | Auth | Corpo → Resposta |
|--------|------|------|------------------|
| POST | `/api/payments` | USER + Idempotency-Key | `{accountId, beneficiaryName, billCode, amount, description?}` → `201 PaymentResponse` (PENDING) |
| POST | `/api/payments/{id}/confirm` | USER (dono) | → `200 PaymentResponse` (PROCESSING) |
| POST | `/api/payments/{id}/cancel` | USER (dono) | → `200 PaymentResponse` (CANCELLED) |
| GET | `/api/payments?status&page&size` | USER | → `PageResponse<PaymentResponse>` |
| GET | `/api/payments/{id}` | USER (dono) | → `PaymentDetailResponse` |

- `PaymentResponse`: `{id, accountId, accountNumber, beneficiaryName, billCode, amount, description, status, failureReason, transactionId, createdAt, updatedAt}`
- `PaymentDetailResponse`: `PaymentResponse` + `history: [{fromStatus, toStatus, reason, changedAt}]`
- `billCode`: de 1 a 48 dígitos.
- Chamada síncrona: na criação do pagamento, o payment-service faz `GET {ACCOUNT_SERVICE_URL}/api/accounts/{id}` repassando o JWT do usuário (*token relay*), com timeout de 2 s para conectar e 3 s para ler. A resposta 404 vira `404 ACCOUNT_NOT_FOUND`. Timeout ou erro 5xx vira `503 ACCOUNT_SERVICE_UNAVAILABLE`.
- Códigos de erro: `PAYMENT_NOT_FOUND`, `INVALID_STATUS_TRANSITION` (409), `ACCOUNT_NOT_ACTIVE`, `AMOUNT_LIMIT_EXCEEDED`.

### transaction-service (8084)

| Método | Rota | Auth | Resposta |
|--------|------|------|----------|
| GET | `/api/transactions?from&to&zone&type&direction&status&accountId&page&size&sort` | USER | `PageResponse<MovementResponse>` |
| GET | `/api/dashboard/summary?from&to&zone` | USER | `DashboardSummary` |

- `MovementResponse`: `{id, referenceId, accountId, accountNumber, type: DEPOSIT|TRANSFER|PAYMENT, direction: IN|OUT, status: COMPLETED|FAILED|CANCELLED, amount, counterpartyName, counterpartyAccountNumber, description, occurredAt}`
- `sort`: `occurredAt` ou `amount`, com `,asc` ou `,desc`. Padrão: `occurredAt,desc`. O período máximo é de 366 dias (`422 PERIOD_TOO_LONG`). Sem `from`/`to`, consideram-se os últimos 30 dias.
- `DashboardSummary`: `{from, to, totalIn, totalOut, net, transactionCount, recent: MovementResponse[5], daily: [{date, totalIn, totalOut}]}`. Os totais consideram só movimentações `COMPLETED`.
- **Consistência eventual**: o histórico é alimentado por eventos e pode levar alguns segundos para refletir uma operação. O saldo oficial é sempre o do account-service.

### notification-service (8085)

| Método | Rota | Auth | Resposta |
|--------|------|------|----------|
| GET | `/api/notifications?unreadOnly&page&size` | USER | `PageResponse<NotificationResponse>` |
| GET | `/api/notifications/unread-count` | USER | `{count}` |
| PATCH | `/api/notifications/{id}/read` | USER (dono) | `204` (idempotente; notificação de outro usuário → `404 NOTIFICATION_NOT_FOUND`) |
| PATCH | `/api/notifications/read-all` | USER | `{updated}` |

- `NotificationResponse`: `{id, type, title, message, referenceId, read, createdAt}`
- `type`: `TRANSFER_SENT`, `TRANSFER_RECEIVED`, `DEPOSIT_COMPLETED`, `PAYMENT_COMPLETED`, `PAYMENT_FAILED`, `PAYMENT_CANCELLED`

## 5. Eventos (RabbitMQ)

Exchange `payflow.events` (topic, durável). Os contratos estão em `com.payflow.common.events` e a topologia em `com.payflow.common.messaging.RabbitTopology`.

| Routing key | Payload | Produtor | Filas consumidoras |
|-------------|---------|----------|--------------------|
| `account.transaction.completed` | `LedgerTransactionCompletedEvent` | account | `transaction.ledger-events`, `notification.ledger-events` |
| `payment.debit.requested` | `PaymentDebitRequestedEvent` | payment | `account.payment-debit-requests` |
| `payment.debit.processed` | `PaymentDebitProcessedEvent` | account | `payment.debit-results` |
| `payment.status.changed` | `PaymentStatusChangedEvent` (só estados finais) | payment | `transaction.payment-events`, `notification.payment-events` |

**Garantias e falhas**

- **Publicação**: sempre via *Transactional Outbox* (`OutboxWriter` dentro da transação de negócio + `OutboxRelay` com publisher confirms). A entrega é *at-least-once*.
- **Consumo**: ack automático depois que o listener termina sem exceção.
  - Quando o listener lança exceção, a mensagem é reprocessada até 4 vezes, com backoff exponencial de 1 s a 10 s. Esgotadas as tentativas, vai para `<fila>.dlq`.
  - Erros de conversão (JSON inválido) vão direto para a DLQ.
- **Idempotência dos consumidores**:
  - account-service: tabela `payment_debits`, com `payment_id` como chave primária.
  - payment-service: ignora o resultado se o pagamento não está mais em `PROCESSING`.
  - transaction-service: coluna única `event_key` em `movements` (`eventId:accountId:direction`).
  - notification-service: índice único `(event_id, user_id)`.
  - Os inserts usam `INSERT ... ON CONFLICT DO NOTHING`.

### Saga do pagamento (coreografia)

```
Usuário ─POST /confirm─► payment-service: PENDING→PROCESSING + outbox(payment.debit.requested)
                                   │
account-service ◄──────────────────┘  trava conta, valida dono/status/saldo
   ├─ sucesso: debita, grava transação PAYMENT + ledger, payment_debits(SUCCEEDED),
   │           outbox(payment.debit.processed success) + outbox(account.transaction.completed)
   └─ falha:   payment_debits(REJECTED), outbox(payment.debit.processed failure)
                                   │
payment-service ◄──────────────────┘  PROCESSING→COMPLETED|FAILED + outbox(payment.status.changed)
```

## 6. Convenções de código (todos os serviços)

- **Classe principal**: `@SpringBootApplication(scanBasePackages = {"com.payflow.<svc>", "com.payflow.common"})`, com `@EntityScan` e `@EnableJpaRepositories` apontando para `com.payflow.<svc>` e `com.payflow.common.outbox`. Exceções:
  - Serviços sem outbox (transaction e notification) varrem apenas `common.error`, `common.security`, `common.messaging` e `common.web`.
  - O auth-service varre apenas `common.error` e `common.web` e tem configuração de segurança própria.
- **Pacotes por serviço**: `config`, `domain` (entidades e enums com comportamento), `repository`, `service`, `web` (controllers), `web.dto` (records), `messaging` (listeners) e `mapper` quando necessário.
- **Entidades**: sem setters públicos para campos sensíveis, com métodos de negócio (`account.debit(...)`, `payment.transitionTo(...)`). IDs `UUID` com `@GeneratedValue(strategy = GenerationType.UUID)`. Enums com `@Enumerated(EnumType.STRING)`. Datas em `Instant`.
- **Banco**: Flyway (`src/main/resources/db/migration/V1__init.sql`, ...) com `ddl-auto: validate` e `open-in-view: false`.
- **Testes**:
  - Unitários terminam em `*Test` (JUnit 5, Mockito, AssertJ) e rodam no Surefire.
  - De integração terminam em `*IT` (Testcontainers com `@ServiceConnection`) e rodam no Failsafe, na fase `mvn verify`.
  - Para controllers: MockMvc com `SecurityMockMvcRequestPostProcessors.jwt()`.
  - Nos testes, desligue o relay da outbox (`payflow.outbox.relay.enabled=false`) e os listeners (`spring.rabbitmq.listener.simple.auto-startup=false`) quando o teste não precisar de RabbitMQ.
- **Build**: `<finalName>app</finalName>` em todo serviço (o `backend/Dockerfile` espera `target/app.jar`).
