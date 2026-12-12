# PayFlow

Plataforma full stack de **pagamentos simulados** em **microsserviços**: cadastro e login, contas, depósitos, transferências, pagamentos com máquina de estados, histórico com filtros, dashboard e notificações.

> ⚠️ Projeto educacional e de portfólio. Não movimenta dinheiro real e não se integra a instituições financeiras.

## Arquitetura em 30 segundos

```
Navegador ──► Nginx :3000 (SPA React + gateway /api)
                ├─► auth-service         :8081  JWT RS256, refresh rotativo, JWKS      [auth_db, Redis]
                ├─► account-service      :8082  contas, ledger, depósito, transferência [account_db]
                ├─► payment-service      :8083  pagamentos (saga via RabbitMQ)          [payment_db]
                ├─► transaction-service  :8084  histórico + dashboard (read model)      [transaction_db, Redis]
                └─► notification-service :8085  notificações                           [notification_db]
                         ▲  eventos: RabbitMQ (exchange payflow.events, outbox, DLQ)
```

Detalhes: [docs/03-arquitetura.md](docs/03-arquitetura.md).

## Stack

| Camada | Tecnologias |
|--------|-------------|
| Backend | Java 21, Spring Boot 3.5, Spring Security (resource server + JWT), Spring Data JPA, Flyway, Spring AMQP, Spring Data Redis, springdoc-openapi, Maven multi-módulo |
| Frontend | React 19, TypeScript, Vite 6, Tailwind CSS 4, TanStack Query 5, React Router 7, Axios |
| Dados e mensageria | PostgreSQL 17, Redis 7, RabbitMQ 3.13 |
| Testes | JUnit 5, Mockito, AssertJ, Spring Boot Test, MockMvc, Testcontainers, Awaitility |
| Infra | Docker, Docker Compose, Nginx, Jenkins; AWS documentada em [docs/05](docs/05-deploy-aws.md), **sem nada provisionado** |

## Pré-requisitos

- **Docker** com Compose v2 e cerca de **4 GB de RAM livres**. É o suficiente para rodar tudo.
- Para desenvolver fora do Docker: JDK 21, Maven 3.9+ e Node.js 22.

## Como executar (tudo em Docker)

```bash
cp .env.example .env          # ajuste as senhas
docker compose up --build     # o primeiro build baixa dependências e demora alguns minutos
```

| O quê | Onde |
|-------|------|
| Aplicação | http://localhost:3000 |
| Login de administrador | `ADMIN_EMAIL` / `ADMIN_PASSWORD` do `.env` (padrão `admin@payflow.local` / `Admin@12345`) |
| Swagger de cada serviço | http://localhost:8081/swagger-ui.html … http://localhost:8085/swagger-ui.html |
| RabbitMQ (filas, DLQs) | http://localhost:15672 (usuário/senha do `.env`) |
| Saúde | http://localhost:808X/actuator/health |

Parar: `docker compose down`. Apagar também os dados: `docker compose down -v`.

## Como executar em modo desenvolvimento

```bash
# 1. Infraestrutura
docker compose up -d postgres redis rabbitmq

# 2. Backend: um terminal por serviço (auth primeiro: os outros buscam a chave pública nele)
cd backend
mvn -pl common -am install -DskipTests
mvn -pl auth-service spring-boot:run
mvn -pl account-service spring-boot:run
mvn -pl payment-service spring-boot:run
mvn -pl transaction-service spring-boot:run
mvn -pl notification-service spring-boot:run

# 3. Frontend (o proxy do Vite faz o papel do gateway)
cd frontend
npm install
npm run dev                    # http://localhost:5173
```

Os valores padrão dos `application.yml` já apontam para `localhost` com usuário e senha `payflow`. Se mudar as senhas no `.env`, exporte as mesmas variáveis (`DB_PASSWORD`, `RABBITMQ_PASSWORD`) nos terminais do backend.

## Testes

```bash
cd backend
mvn test      # unitários (*Test): rápidos, sem Docker
mvn verify    # unitários + integração (*IT): exigem Docker (Testcontainers)

cd frontend
npm run typecheck
npm run build
```

Destaques dos testes de integração:

- **Transferências concorrentes**: 10 transferências paralelas de R$ 80 numa conta com R$ 100 → exatamente uma passa. Transferências cruzadas A↔B rodam sem deadlock e mantêm a invariante do ledger.
- **Idempotência**: a mesma `Idempotency-Key` enviada 5 vezes gera uma única transação. Um evento reentregue não duplica histórico nem notificação.
- **Mensageria real**: um JSON inválido vai para a DLQ.
- **Autenticação**: login → refresh → reuso de refresh token revoga a sessão.

## Roteiro de validação manual

1. Cadastre dois usuários (A e B) em janelas anônimas diferentes e abra uma conta para cada.
2. Em A: deposite R$ 100. O saldo muda na hora. Em poucos segundos, o dashboard, o histórico e a notificação (sino) refletem o depósito.
3. Em A: transfira R$ 30 para o número da conta de B. Confira o nome mascarado na confirmação e o comprovante. B recebe a notificação.
4. Em A: tente transferir R$ 1.000 → **saldo insuficiente**.
5. Em A: crie um pagamento de R$ 50 e confirme. Ele passa por *Processando* e vira *Concluído*.
6. Crie outro pagamento maior que o saldo e confirme. Ele termina em *Falhou*, com o motivo, e aparece no histórico como falho.
7. Como admin (`/admin`): bloqueie a conta de B. Uma transferência de A para B passa a ser recusada.
8. Resiliência: `docker compose stop notification-service`, faça uma transferência e veja a mensagem esperando na fila (UI do RabbitMQ). Depois, `docker compose start notification-service`: a notificação é criada.
9. RabbitMQ UI → *Queues*: as filas `*.dlq` devem estar vazias no uso normal.

## Variáveis de ambiente

| Variável | Serviço(s) | Padrão | Descrição |
|----------|-----------|--------|-----------|
| `POSTGRES_USER` / `POSTGRES_PASSWORD` | compose → `DB_USERNAME`/`DB_PASSWORD` | `payflow` | credenciais do PostgreSQL |
| `RABBITMQ_USER` / `RABBITMQ_PASSWORD` | compose → `RABBITMQ_USERNAME`/`RABBITMQ_PASSWORD` | `payflow` | credenciais do RabbitMQ |
| `ADMIN_EMAIL` / `ADMIN_PASSWORD` / `ADMIN_NAME` | auth | `admin@payflow.local` / `Admin@12345` | administrador criado na primeira subida |
| `AUTH_COOKIE_SECURE` | auth | `false` | `true` obrigatório com HTTPS |
| `JWT_KEY_FILE` | auth | `./data/jwt-key.json` | chave RSA; gerada automaticamente se não existir |
| `JWT_JWK_SET_URI` | account, payment, transaction, notification | `http://localhost:8081/.well-known/jwks.json` | onde buscar a chave pública |
| `ACCOUNT_SERVICE_URL` | payment | `http://localhost:8082` | chamada REST síncrona |
| `DB_URL`, `REDIS_HOST`, `REDIS_PORT`, `RABBITMQ_HOST`, `RABBITMQ_PORT`, `SERVER_PORT` | conforme o serviço | `localhost` / portas padrão | conexões |

Nenhum serviço externo pago é necessário para rodar o projeto.

## Documentação

- [Requisitos e regras de negócio](docs/01-requisitos-e-regras.md)
- [Modelo de dados](docs/02-modelo-de-dados.md)
- [Arquitetura](docs/03-arquitetura.md)
- [Contratos de API e eventos](docs/04-contratos-e-convencoes.md)
- [Deploy na AWS: opções e custos estimados](docs/05-deploy-aws.md)
- [ADRs](docs/adr/)

## Estrutura

```
backend/
  common/                  biblioteca compartilhada (erros, segurança, eventos, outbox, RabbitMQ)
  auth-service/  account-service/  payment-service/  transaction-service/  notification-service/
  Dockerfile               um Dockerfile para todos os serviços (ARG SERVICE)
frontend/                  SPA React + nginx.conf (gateway)
infra/docker/postgres/     script que cria um banco por serviço
docs/                      documentação e ADRs
docker-compose.yml  .env.example  Jenkinsfile
```

## Limitações conhecidas

- Consistência eventual no histórico, no dashboard e nas notificações (atraso de segundos). Saldo e extrato por conta são sempre consistentes.
- Sem circuit breaker, service discovery ou tracing distribuído. A DLQ é reprocessada manualmente.
- Notificações por *polling* a cada 15 s.
- Não há Maven Wrapper no repositório. Gere com `mvn -N wrapper:wrapper`, se quiser.
- Spring Boot 3.5.x foi escolhido por estabilidade. Planeje a migração para a linha 4.x.
