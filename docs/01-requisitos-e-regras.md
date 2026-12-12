# PayFlow — Requisitos e Regras de Negócio

> Versão 1.0. Implementado em microsserviços ([ADR-004](adr/ADR-004-microsservicos.md)); as regras abaixo valem para todos os serviços.
> Projeto educacional. Nenhum dinheiro real é movimentado.

## 1. Escopo

O PayFlow é uma plataforma de pagamentos **simulados**. Usuários criam contas financeiras fictícias,
fazem depósitos simulados, transferem valores entre contas da plataforma, pagam cobranças simuladas
e acompanham histórico, dashboard e notificações.

### Fora do escopo (decisão consciente)

- Integração com bancos, PIX, boletos ou gateways reais.
- Múltiplas moedas (tudo em BRL).
- Juros, tarifas, cartões e investimentos.
- OAuth 2.0 / login social (será reavaliado depois que o JWT próprio estiver funcionando).

---

## 2. Atores

| Ator | Descrição |
|------|-----------|
| Visitante | Pessoa não autenticada. Pode apenas se cadastrar e fazer login. |
| Usuário (`ROLE_USER`) | Gerencia as próprias contas, transferências, pagamentos e notificações. |
| Administrador (`ROLE_ADMIN`) | Consulta usuários e contas da plataforma e pode bloquear/desbloquear contas. Não movimenta dinheiro em nome de terceiros. |

---

## 3. Requisitos funcionais

### 3.1 Autenticação e usuários

| ID | Requisito |
|----|-----------|
| RF-01 | Cadastrar usuário com nome completo, e-mail e senha. |
| RF-02 | Autenticar com e-mail e senha, retornando *access token* (JWT) e *refresh token*. |
| RF-03 | Renovar o *access token* a partir de um *refresh token* válido. |
| RF-04 | Fazer logout, revogando o *refresh token*. |
| RF-05 | Consultar os dados do usuário autenticado (`/me`). |
| RF-06 | Proteger todos os endpoints, exceto cadastro, login, refresh e documentação. |
| RF-07 | Administrador lista usuários e contas e bloqueia/desbloqueia contas. |

### 3.2 Contas

| ID | Requisito |
|----|-----------|
| RF-08 | Criar conta financeira simulada para o usuário autenticado. |
| RF-09 | Listar as contas do usuário autenticado. |
| RF-10 | Consultar dados e saldo de uma conta própria. |
| RF-11 | Realizar depósito simulado em conta própria (forma de "colocar dinheiro" no sistema). |
| RF-12 | Consultar o extrato (histórico) de uma conta própria. |

### 3.3 Transferências

| ID | Requisito |
|----|-----------|
| RF-13 | Transferir valor de uma conta própria para qualquer conta ativa da plataforma, identificada pelo número da conta. |
| RF-14 | Retornar comprovante da transferência (id, valor, contas, data, saldo resultante da origem). |

### 3.4 Pagamentos

| ID | Requisito |
|----|-----------|
| RF-15 | Criar uma solicitação de pagamento simulado (beneficiário, código da cobrança, valor, descrição). |
| RF-16 | Confirmar um pagamento pendente, disparando seu processamento. |
| RF-17 | Cancelar um pagamento pendente. |
| RF-18 | Consultar pagamentos e o histórico de mudanças de status de cada um. |

### 3.5 Histórico e dashboard

| ID | Requisito |
|----|-----------|
| RF-19 | Listar movimentações do usuário com filtros por período, tipo (`DEPOSIT`, `TRANSFER`, `PAYMENT`), direção (entrada/saída) e status. |
| RF-20 | Paginar e ordenar o histórico (padrão: mais recentes primeiro, 20 itens por página, máximo 100). |
| RF-21 | Fornecer resumo para o dashboard: saldo total, total de entradas e saídas no período, quantidade de transações, últimas movimentações e série diária para gráfico. |

### 3.6 Notificações

| ID | Requisito |
|----|-----------|
| RF-22 | Gerar notificações de forma assíncrona para: transferência enviada, transferência recebida, pagamento concluído, pagamento recusado. |
| RF-23 | Listar notificações do usuário (paginadas) e marcar como lidas. |
| RF-24 | Informar a quantidade de notificações não lidas. |

---

## 4. Requisitos não funcionais

| ID | Categoria | Requisito |
|----|-----------|-----------|
| RNF-01 | Consistência | Operações financeiras são atômicas: ou tudo é gravado, ou nada. |
| RNF-02 | Concorrência | Operações simultâneas sobre a mesma conta nunca podem gerar saldo negativo nem perda de atualização. |
| RNF-03 | Idempotência | Transferências, depósitos e pagamentos aceitam o cabeçalho `Idempotency-Key`; repetir a mesma requisição não duplica a operação. |
| RNF-04 | Segurança | Senhas com BCrypt; JWT assinado; HTTPS em produção; segredos apenas por variáveis de ambiente. |
| RNF-05 | Autorização | Um usuário nunca acessa dados de contas de outro usuário (respostas `404` para não revelar a existência do recurso). |
| RNF-06 | Auditabilidade | Todo movimento de saldo gera lançamentos imutáveis (ledger); registros financeiros nunca são apagados nem editados. |
| RNF-07 | Precisão | Valores monetários com `BigDecimal` no Java e `NUMERIC(19,2)` no banco. Nunca `double`/`float`. |
| RNF-08 | Tempo | Datas armazenadas em UTC (`TIMESTAMPTZ`); exibidas no fuso do usuário pelo frontend. |
| RNF-09 | Desempenho | Consultas de saldo e histórico com p95 < 300 ms em ambiente local com 100 mil movimentações (meta de referência). |
| RNF-10 | Testabilidade | Cobertura mínima de 80% nas classes de serviço dos módulos financeiros; testes de concorrência obrigatórios para transferências. |
| RNF-11 | Documentação | API documentada via OpenAPI/Swagger; README com instruções de execução. |
| RNF-12 | Observabilidade | Logs estruturados com id de correlação por requisição; health check via Spring Boot Actuator. |
| RNF-13 | Portabilidade | Todo o ambiente sobe com `docker compose up`. |
| RNF-14 | Erros | Respostas de erro padronizadas no formato RFC 9457 (Problem Details), suportado nativamente pelo Spring. |

---

## 5. Regras de negócio

### 5.1 Usuários

- **RN-01** — E-mail é único (comparação sem diferenciar maiúsculas/minúsculas).
- **RN-02** — Senha com no mínimo 8 caracteres, contendo ao menos uma letra e um número.
- **RN-03** — Todo usuário cadastrado pelo endpoint público recebe `ROLE_USER`. Administradores são criados apenas por *seed*/migração.
- **RN-04** — Após 5 tentativas de login falhas em 15 minutos, o login daquele e-mail é bloqueado por 15 minutos. *(Implementação prevista na Fase 3; pode usar Redis na Fase 7.)*

### 5.2 Contas

- **RN-05** — Cada usuário pode ter no máximo **3 contas**.
- **RN-06** — Número da conta: 8 dígitos gerados pelo sistema, únicos; agência fixa `0001`.
- **RN-07** — Toda conta começa com saldo `0,00` e status `ACTIVE`.
- **RN-08** — O saldo **nunca** pode ser negativo (sem cheque especial).
- **RN-09** — Status possíveis: `ACTIVE`, `BLOCKED`, `CLOSED`.
  - `BLOCKED`: não envia nem recebe valores; pode ser consultada.
  - `CLOSED`: só pode ser encerrada pelo titular com saldo zero e sem pagamentos pendentes; é irreversível.
- **RN-10** — Depósito simulado: entre R$ 0,01 e R$ 5.000,00 por operação, apenas em conta própria e ativa.

### 5.3 Transferências

- **RN-11** — Valor mínimo R$ 0,01; máximo R$ 10.000,00 por operação; no máximo 2 casas decimais.
- **RN-12** — A conta de origem deve pertencer ao usuário autenticado e estar `ACTIVE`.
- **RN-13** — A conta de destino deve existir, estar `ACTIVE` e ser diferente da origem.
- **RN-14** — Saldo da origem ≥ valor da transferência, verificado **com a conta bloqueada para escrita** (ver arquitetura, seção de concorrência).
- **RN-15** — Transferência é síncrona: retorna `COMPLETED` ou é rejeitada com erro. Transferências rejeitadas **não** são persistidas como movimentação (são registradas apenas em log).
- **RN-16** — Uma transferência gera exatamente 1 transação e 2 lançamentos (débito na origem, crédito no destino) de mesmo valor.
- **RN-17** — Transferências entre contas do mesmo usuário são permitidas.

### 5.4 Pagamentos

- **RN-18** — Pagamento possui: conta de origem (própria), nome do beneficiário, código da cobrança (até 48 dígitos), valor (mesmos limites da RN-11) e descrição opcional.
- **RN-19** — Máquina de estados:

```
            confirmar               saldo OK
PENDING ───────────────► PROCESSING ─────────► COMPLETED
   │                         │
   │ cancelar                │ saldo insuficiente / conta bloqueada
   ▼                         ▼
CANCELLED                  FAILED
```

  | De | Para | Quem/quando |
  |----|------|-------------|
  | `PENDING` | `PROCESSING` | Usuário confirma o pagamento. |
  | `PENDING` | `CANCELLED` | Usuário cancela. |
  | `PROCESSING` | `COMPLETED` | Processamento debita o saldo com sucesso. |
  | `PROCESSING` | `FAILED` | Saldo insuficiente ou conta não ativa no momento do processamento. |

  Qualquer outra transição é inválida e retorna `409 Conflict`. `COMPLETED`, `FAILED` e `CANCELLED` são estados finais.

- **RN-20** — O saldo **só é debitado** na transição `PROCESSING → COMPLETED`. Criar um pagamento não reserva saldo.
- **RN-21** — Pagamento `PENDING` expira (vira `CANCELLED`) após 24 horas sem confirmação. *(Job agendado — pode ficar para depois do MVP.)*
- **RN-22** — Toda transição de status é registrada no histórico do pagamento, com data e motivo.
- **RN-23** — Na Fase 4 o processamento acontece de forma síncrona logo após a confirmação. Na Fase 7 avaliaremos movê-lo para um consumidor RabbitMQ (aí o status `PROCESSING` passa a ser visível ao usuário).

### 5.5 Histórico

- **RN-24** — O histórico é imutável: movimentações não são editadas nem excluídas. Correções futuras seriam feitas por estorno (nova transação), fora do escopo inicial.
- **RN-25** — Para quem recebe uma transferência, ela aparece como entrada; para quem envia, como saída.
- **RN-26** — Período máximo de consulta em um filtro: 1 ano.

### 5.6 Notificações

- **RN-27** — Notificações são geradas **após** a confirmação (commit) da operação financeira. Falha na notificação nunca desfaz a operação financeira.
- **RN-28** — O mesmo evento não pode gerar notificação duplicada (consumidor idempotente).

### 5.7 Administração

- **RN-29** — Administrador pode bloquear/desbloquear qualquer conta, informando um motivo.
- **RN-30** — Administrador não realiza transferências, depósitos nem pagamentos em contas de terceiros.

---

## 6. Suposições adotadas

| # | Suposição | Motivo |
|---|-----------|--------|
| S-1 | Existe **depósito simulado** (não estava no escopo original). | Sem ele não há como uma conta ter saldo para transferir ou pagar. |
| S-2 | Pagamento é feito a um **beneficiário externo fictício** (simula boleto), não a outra conta da plataforma. | Diferencia claramente pagamento de transferência. |
| S-3 | Limites de valores (R$ 5.000 / R$ 10.000) e máximo de 3 contas. | Dão regras de validação reais para testar. Todos configuráveis via `application.yml`. |
| S-4 | Sem limite diário de transferência no MVP. | Pode ser adicionado depois como evolução (bom exercício de regra de negócio). |
| S-5 | Não há verificação de e-mail nem recuperação de senha no MVP. | Exigiriam serviço de e-mail externo. |
