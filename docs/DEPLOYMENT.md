# Deploying JobTrackr to AWS

> Status: **not deployed yet.** This is the target design and a step-by-step plan. Locally, the same
> images run with `docker compose --profile app up`.

## Target architecture

```mermaid
flowchart LR
    U[Browser] --> CF[CloudFront + ACM cert]
    CF --> ALB[Application Load Balancer]
    ALB --> FE[ECS Fargate: frontend<br/>nginx + SPA]
    FE --> BE[ECS Fargate: backend<br/>Spring Boot]
    BE --> RDS[(RDS PostgreSQL 16<br/>pgvector extension)]
    BE --> EC[(ElastiCache Redis)]
    BE --> MSK[[MSK Serverless / Kafka]]
    BE --> SM[Secrets Manager]
    BE --> SES[Amazon SES SMTP]
    BE --> AI[Anthropic / OpenAI APIs]
```

| Component | AWS service | Notes |
|---|---|---|
| Containers | ECS on Fargate | 2 services from the two Dockerfiles; images in ECR |
| Database | RDS for PostgreSQL 16 | `CREATE EXTENSION vector` is allowed for the master user (Flyway V3 runs it) |
| Cache | ElastiCache for Redis | Optional at runtime: the app fails open if it's down |
| Kafka | MSK Serverless (IAM auth) | Requires the `aws-msk-iam-auth` library and SASL settings. Cheaper alternative for a personal deployment: one small EC2 running the Kafka container |
| Secrets | Secrets Manager → ECS task env | `JWT_SECRET`, `DB_PASSWORD`, `ANTHROPIC_API_KEY` |
| Email | SES SMTP endpoint | `MAIL_HOST`, `MAIL_PORT=587`, SMTP credentials |
| TLS | ACM certificate on the ALB / CloudFront | Set `JOBTRACKR_COOKIE_SECURE=true` |

**Embedding model:** the ONNX model (~90 MB) downloads on first start into `MODEL_CACHE_DIR`. On Fargate either
mount EFS at that path or set `JOBTRACKR_EMBEDDING_PROVIDER=openai` (384 dimensions are configured, so the
schema doesn't change).

## Environment for the backend task

```
SPRING_PROFILES_ACTIVE=prod
DB_URL=jdbc:postgresql://<rds-endpoint>:5432/jobtrackr
DB_USERNAME=jobtrackr
DB_PASSWORD=<secret>
REDIS_HOST=<elasticache-endpoint>
KAFKA_BOOTSTRAP_SERVERS=<msk-bootstrap>
JWT_SECRET=<secret, 48+ random bytes>
JOBTRACKR_COOKIE_SECURE=true
JOBTRACKR_CORS_ORIGINS=https://<your-domain>
JOBTRACKR_CHAT_PROVIDER=anthropic
ANTHROPIC_API_KEY=<secret>
JOBTRACKR_EMBEDDING_PROVIDER=transformers
MODEL_CACHE_DIR=/mnt/models
JOBTRACKR_EMAIL_ENABLED=true
MAIL_HOST=email-smtp.<region>.amazonaws.com
MAIL_PORT=587
```

The `prod` profile has **no fallback values** for connection details or secrets: a missing variable stops
startup instead of silently using a dev default. Health checks: `/actuator/health/liveness` and
`/actuator/health/readiness`.

## Steps

1. Create the ECR repositories `jobtrackr-backend` and `jobtrackr-frontend`.
2. Create the VPC (2 AZs, private subnets for tasks and data stores), then RDS, ElastiCache and MSK in the
   private subnets.
3. Put secrets in Secrets Manager. Create the task execution role with read access to them.
4. Create the ECS cluster and two task definitions with the environment above. Set the frontend nginx upstream to
   the backend service (Service Connect name `backend`).
5. Create the ALB with HTTPS (ACM) → frontend target group; the frontend proxies `/api` to the backend.
6. CI/CD: add a deploy job to GitHub Actions using **OIDC** (`aws-actions/configure-aws-credentials`, no
   long-lived keys). Build, push to ECR, then `aws ecs update-service --force-new-deployment`.
7. Smoke test: register, import a JD, upload `frontend/public/sample-resume.tex`, run a match.

## Cost notes

MSK and NAT gateways dominate the bill for a hobby deployment. For a personal instance, one `t4g.small` EC2 running
`docker compose --profile app up` behind Caddy/nginx with Let's Encrypt costs a fraction of the managed setup. The
managed design above is what you would run for real users.
