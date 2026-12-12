# PayFlow — Deploy na AWS (proposta, **não executada**)

> ⚠️ **Nenhum recurso da AWS foi criado nem deve ser criado sem sua autorização explícita.** Este documento só apresenta opções e **estimativas de custo**, para você decidir. Os valores são aproximados (on-demand, região us-east-1, consultados em dez/2026 em fontes públicas) e **devem ser conferidos na [AWS Pricing Calculator](https://calculator.aws/)** antes de qualquer decisão. Em `sa-east-1` (São Paulo) os preços costumam ser **bem mais altos** (ex.: RDS `db.t4g.micro` ≈ US$ 25/mês contra ≈ US$ 12 em us-east-1).

## Opção A — Uma instância EC2 com Docker Compose (recomendada para portfólio)

Mesmo `docker-compose.yml` do ambiente local, rodando numa única VM.

| Item | Especificação | Custo estimado/mês |
|------|---------------|--------------------|
| EC2 `t4g.medium` (ARM, 2 vCPU, 4 GiB) | 24 h × 30 dias, a US$ 0,0336/h | ≈ US$ 24,50 |
| EBS gp3 | 30 GB | ≈ US$ 2,40 |
| IPv4 público | US$ 0,005/h | ≈ US$ 3,65 |
| Transferência de dados | baixo tráfego (portfólio) | ≈ US$ 0–1 |
| **Total** | | **≈ US$ 30–32/mês** |

Como reduzir:

- Desligar a instância quando não estiver em uso. Você paga só EBS e IP enquanto ela estiver parada; o IP elástico parado continua sendo cobrado.
- Usar Free Tier, se a sua conta for elegível. As regras do Free Tier mudaram em 2025; confira a sua conta.
- 4 GiB é o mínimo prático para 5 JVMs + Postgres + RabbitMQ + Redis. Limite o heap com `JAVA_OPTS=-Xmx256m` por serviço.

Passos (só depois da sua autorização):

1. Criar a instância (Amazon Linux 2023 ARM), Security Group liberando **apenas** 22 (só do seu IP) e 80/443.
2. Instalar Docker e o plugin compose; clonar o repositório; criar `.env` com senhas fortes.
3. `docker compose up -d --build`.
4. HTTPS: colocar um Caddy ou Nginx com Let's Encrypt na frente (precisa de um domínio). Com HTTPS ativo, definir `AUTH_COOKIE_SECURE=true`.
5. **Não** publicar as portas 5432, 5672, 15672, 6379 nem 8081–8085 no Security Group.

## Opção B — Serviços gerenciados (mais próximo de produção)

| Item | Especificação | Custo estimado/mês |
|------|---------------|--------------------|
| ECS Fargate | 6 tarefas (5 serviços + frontend), 0,25 vCPU / 0,5–1 GB cada | ≈ US$ 50–80 |
| Application Load Balancer | 1 ALB, baixo tráfego | ≈ US$ 18–22 |
| RDS PostgreSQL `db.t4g.micro` | Single-AZ, 20 GB gp3 | ≈ US$ 15 |
| ElastiCache (Redis/Valkey) | menor nó, ou serverless | ≈ US$ 12–15 |
| Amazon MQ para RabbitMQ | menor broker de instância única | **conferir na calculadora** (clusters `mq.m7g.large` custam ≈ US$ 0,27/h por nó) |
| NAT Gateway (se as tarefas ficarem em subnet privada) | 1 NAT | ≈ US$ 33 + tráfego |
| ECR, CloudWatch Logs, Secrets Manager | baixo volume | ≈ US$ 3–8 |
| **Total** | | **≈ US$ 150–200+/mês** |

Esta opção só faz sentido se o objetivo for demonstrar operação em serviços gerenciados.

## Variáveis e segredos a configurar em qualquer opção

| Variável | Onde | Observação |
|----------|------|------------|
| `POSTGRES_PASSWORD` / `DB_PASSWORD` | todos os serviços | senha forte; em B, no Secrets Manager |
| `RABBITMQ_PASSWORD` | todos menos auth | idem |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | auth-service | trocar o padrão `Admin@12345` |
| `JWT_KEY_FILE` | auth-service | arquivo persistente (volume/EFS). Se a chave mudar, todos precisam relogar |
| `AUTH_COOKIE_SECURE=true` | auth-service | obrigatório com HTTPS |
| `JWT_JWK_SET_URI` | account, payment, transaction, notification | URL interna do auth-service |
| `ACCOUNT_SERVICE_URL` | payment-service | URL interna do account-service |

## Fontes dos preços

- [EC2 On-Demand Pricing](https://aws.amazon.com/ec2/pricing/on-demand/) · [t4g.medium (Holori)](https://calculator.holori.com/aws/ec2/t4g.medium/us-east-1)
- [Cobrança de IPv4 público (AWS News Blog)](https://aws.amazon.com/blogs/aws/new-aws-public-ipv4-address-charge-public-ip-insights)
- [RDS for PostgreSQL pricing](https://aws.amazon.com/rds/postgresql/pricing) · [db.t4g.micro (Bytebase)](https://www.bytebase.com/dbcost/rds/instance/db.t4g.micro/)
- [Amazon MQ pricing](https://aws.amazon.com/amazon-mq/pricing/)
