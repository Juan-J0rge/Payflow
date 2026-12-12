# PayFlow — Modelo de Dados

> Versão 1.0. O diagrama abaixo é o **modelo conceitual** (Fase 1). Na arquitetura de microsserviços ([ADR-004](adr/ADR-004-microsservicos.md)) as tabelas estão distribuídas em bancos separados, e **relacionamentos entre bancos não têm chave estrangeira**: são apenas ids (UUID) recebidos por API ou evento.
>
> A fonte da verdade do esquema é sempre a migration Flyway de cada serviço (`backend/<serviço>/src/main/resources/db/migration/V1__init.sql`).

## 0. Distribuição por serviço

| Banco | Serviço | Tabelas |
|-------|---------|---------|
| `auth_db` | auth-service | `users`, `refresh_tokens` |
| `account_db` | account-service | `accounts` (com `user_id` e `owner_name` copiados do token), `transactions`, `ledger_entries`, `payment_debits` (idempotência do débito de pagamento), `outbox_events` |
| `payment_db` | payment-service | `payments`, `payment_status_history`, `outbox_events` |
| `transaction_db` | transaction-service | `movements` (read model, uma linha por conta afetada; `event_key` único) |
| `notification_db` | notification-service | `notifications` (`dedup_key` único) |

Diferenças em relação ao modelo conceitual:

- `PAYMENTS ||--o| TRANSACTIONS` virou referência lógica: `payments.transaction_id` guarda o id da transação criada no account-service, sem FK.
- `USERS ||--o{ ACCOUNTS` e `USERS ||--o{ NOTIFICATIONS`: `user_id` sem FK (o usuário vive no `auth_db`).
- Novas tabelas técnicas: `outbox_events` (Transactional Outbox), `payment_debits`, `movements`.

## 1. Diagrama entidade-relacionamento

```mermaid
erDiagram
    USERS ||--o{ ACCOUNTS : "possui"
    USERS ||--o{ REFRESH_TOKENS : "possui"
    USERS ||--o{ NOTIFICATIONS : "recebe"
    ACCOUNTS ||--o{ LEDGER_ENTRIES : "tem lançamentos"
    ACCOUNTS ||--o{ PAYMENTS : "origem de"
    TRANSACTIONS ||--|{ LEDGER_ENTRIES : "gera 1 ou 2"
    PAYMENTS ||--o| TRANSACTIONS : "liquidado por"
    PAYMENTS ||--|{ PAYMENT_STATUS_HISTORY : "registra"

    USERS {
        uuid id PK
        varchar full_name
        varchar email UK "minúsculo"
        varchar password_hash "BCrypt"
        varchar role "USER | ADMIN"
        timestamptz created_at
        timestamptz updated_at
    }

    REFRESH_TOKENS {
        uuid id PK
        uuid user_id FK
        varchar token_hash UK "SHA-256 do token"
        timestamptz expires_at
        timestamptz revoked_at "nulo = válido"
        timestamptz created_at
    }

    ACCOUNTS {
        uuid id PK
        uuid user_id FK
        char branch "0001"
        char number UK "8 dígitos"
        numeric balance "19,2 CHECK >= 0"
        varchar status "ACTIVE | BLOCKED | CLOSED"
        varchar status_reason
        bigint version "lock otimista"
        timestamptz created_at
        timestamptz updated_at
    }

    TRANSACTIONS {
        uuid id PK
        varchar type "DEPOSIT | TRANSFER | PAYMENT"
        numeric amount "19,2 CHECK > 0"
        uuid source_account_id FK "nulo em DEPOSIT"
        uuid destination_account_id FK "nulo em PAYMENT"
        uuid initiated_by FK "users.id"
        varchar idempotency_key "UK com initiated_by"
        varchar description
        timestamptz created_at
    }

    LEDGER_ENTRIES {
        uuid id PK
        uuid transaction_id FK
        uuid account_id FK
        varchar direction "DEBIT | CREDIT"
        numeric amount "19,2 CHECK > 0"
        numeric balance_after "19,2"
        timestamptz created_at
    }

    PAYMENTS {
        uuid id PK
        uuid account_id FK
        uuid requested_by FK "users.id"
        varchar beneficiary_name
        varchar bill_code
        numeric amount "19,2 CHECK > 0"
        varchar description
        varchar status "PENDING..CANCELLED"
        varchar failure_reason
        uuid transaction_id FK "preenchido em COMPLETED"
        varchar idempotency_key "UK com requested_by"
        bigint version
        timestamptz created_at
        timestamptz updated_at
    }

    PAYMENT_STATUS_HISTORY {
        uuid id PK
        uuid payment_id FK
        varchar from_status "nulo na criação"
        varchar to_status
        varchar reason
        timestamptz changed_at
    }

    NOTIFICATIONS {
        uuid id PK
        uuid user_id FK
        varchar type
        varchar title
        varchar message
        uuid reference_id "transação ou pagamento"
        uuid event_id UK "idempotência do consumidor"
        timestamptz read_at "nulo = não lida"
        timestamptz created_at
    }
```

## 2. Decisões de modelagem

### 2.1 Transação + lançamentos (ledger de partidas dobradas)

Em vez de guardar apenas "transferência de A para B", cada operação gera:

- **1 registro em `transactions`** — o "o quê" (tipo, valor, quem iniciou).
- **1 ou 2 registros em `ledger_entries`** — o "efeito em cada conta" (débito/crédito e saldo após o lançamento).

| Operação | Lançamentos gerados |
|----------|--------------------|
| Depósito | 1 CREDIT na conta |
| Transferência | 1 DEBIT na origem + 1 CREDIT no destino |
| Pagamento concluído | 1 DEBIT na conta de origem |

**Por quê?** É o padrão usado por sistemas financeiros reais:

- O extrato de uma conta vira um `SELECT` simples em `ledger_entries WHERE account_id = ?`, já com sinal correto (entrada/saída) — atende diretamente a RN-25.
- Permite **conferência**: `accounts.balance` deve ser sempre igual à soma dos créditos menos a soma dos débitos da conta. Isso vira um teste de integridade muito forte.
- `balance_after` permite mostrar o saldo linha a linha no extrato.

**Alternativa descartada:** calcular o saldo somando o histórico a cada consulta (sem coluna `balance`). É conceitualmente "mais puro", mas fica lento e complica o controle de concorrência. Mantemos o saldo materializado **e** o ledger, e testamos que eles batem.

### 2.2 Saldo na tabela `accounts`

O saldo é uma coluna `NUMERIC(19,2)` com `CHECK (balance >= 0)`. A regra RN-08 é verificada na aplicação, e o banco funciona como **última linha de defesa**: mesmo com um bug no código, o PostgreSQL recusa um saldo negativo.

### 2.3 Chaves primárias UUID

- Não expõem a quantidade de registros nem permitem "adivinhar" IDs vizinhos (`/accounts/1`, `/accounts/2`...).
- Podem ser gerados pela aplicação antes do `INSERT`.
- Custo: índices maiores que `BIGINT`. Aceitável para o porte do projeto.
- Os usuários identificam contas pelo **número** (`number`), não pelo UUID, nas transferências.

### 2.4 Status como `VARCHAR` + enum Java

Usamos `@Enumerated(EnumType.STRING)` com `CHECK` no banco, em vez do tipo `ENUM` nativo do PostgreSQL, porque adicionar valores a um `ENUM` nativo exige migração mais trabalhosa. `EnumType.ORDINAL` é descartado: reordenar o enum corromperia os dados.

### 2.5 Idempotência

`transactions(initiated_by, idempotency_key)` e `payments(requested_by, idempotency_key)` têm restrição `UNIQUE`. Se o cliente reenviar a mesma requisição (por exemplo, após um timeout de rede), o backend encontra a operação já existente e devolve o mesmo resultado em vez de debitar duas vezes.

### 2.6 Tokens de atualização

Guardamos apenas o **hash** do refresh token. Se o banco vazar, os tokens não podem ser reutilizados. O access token (JWT) não é armazenado: ele é validado pela assinatura e expira em 15 minutos.

### 2.7 Tabelas previstas para fases futuras

| Tabela | Fase | Propósito |
|--------|------|-----------|
| `outbox_events` | 7 | *Transactional Outbox*: garante que o evento só é publicado no RabbitMQ se a transação financeira foi confirmada (resolve o problema de "gravou no banco mas o broker caiu"). |
| `processed_events` | 7 | Alternativa ao `event_id` único, caso mais consumidores precisem de idempotência. |

Elas **não** serão criadas agora para não adicionar complexidade antes da necessidade.

## 3. Índices planejados

| Tabela | Índice | Atende |
|--------|--------|--------|
| `users` | `UNIQUE (lower(email))` | Login, RN-01 |
| `accounts` | `UNIQUE (number)`, `(user_id)` | Busca por número, listagem por usuário |
| `ledger_entries` | `(account_id, created_at DESC)` | Extrato paginado por período |
| `transactions` | `UNIQUE (initiated_by, idempotency_key)` | Idempotência |
| `payments` | `(account_id, status, created_at DESC)`, `UNIQUE (requested_by, idempotency_key)` | Listagem e filtros |
| `notifications` | `(user_id, read_at, created_at DESC)`, `UNIQUE (event_id)` | Não lidas, deduplicação |

## 4. Migrações

O esquema será versionado com **Flyway** (arquivos `V1__create_users.sql`, `V2__...`), e o Hibernate ficará com `ddl-auto: validate`: ele apenas confere se as entidades batem com o banco, sem nunca alterá-lo. Isso é o que equipes profissionais fazem, porque o `ddl-auto: update` não é previsível nem revisável em code review.
