# TechStore — E-Commerce Distribuído Serverless (Cloud Run, Docker, gRPC, JWT e Cloud SQL)

Trabalho Final de **Sistemas Distribuídos (INF / UFG)** implementando uma arquitetura de microsserviços **100% gerenciada no Google Cloud Platform (zero VMs Compute Engine)** com containerização Docker multi-stage, publicação no Artifact Registry, implantação no Google Cloud Run com HTTPS/HTTP2, persistência real no Cloud SQL PostgreSQL e mecanismo completo de resiliência (retries automáticos com backoff exponencial + fallback gracioso).

> 📄 **Guia Completo em PDF (Antes vs. Agora, Por que mudou, Requisitos e Roteiro):**
> Acesse diretamente pelo celular ou computador: **[docs/Guia_Completo_Evolucao_Trabalho_Final.pdf](./docs/Guia_Completo_Evolucao_Trabalho_Final.pdf)**

---

## 1. Arquitetura Serverless Gerenciada (GCP)

![Arquitetura Serverless TechStore no Google Cloud Run](./arquitetura-cloudrun.svg)

### Componentes do Ecossistema

| Módulo | Tecnologia | Hospedagem Gerenciada | Responsabilidade |
|---|---|---|---|
| `frontend` | HTML/CSS/JS + Spring Boot | **Cloud Run (HTTPS)** | Loja TechStore (login, vitrine, carrinho, checkout, Minhas Compras, tema Dark/Light). Lê `GATEWAY_URL` via `/config.json`. |
| `api-gateway` | Spring Boot 4.1 + Spring Security | **Cloud Run (HTTPS)** | Ponto único de entrada REST/JSON, autenticação JWT HS256 (`401`), Bean Validation (`400`), **Retries 3x + Backoff (`503`/`504`)** e tradução JSON ➔ gRPC TLS. |
| `pedido-service` | Spring Boot 4.1 + gRPC + JPA | **Cloud Run (gRPC HTTP/2)** | Orquestra criação/listagem de pedidos, chama `estoque-service` com **Retry 3x + Fallback `PENDENTE_ESTOQUE`** e persiste na tabela `pedidos` do Cloud SQL. |
| `estoque-service` | Spring Boot 4.1 + gRPC + JPA | **Cloud Run (gRPC HTTP/2)** | Catálogo, preços e baixa transacional na tabela `produtos` do Cloud SQL. Suporta `SIMULAR_QUEDA=true` para teste ao vivo de resiliência. |
| `contratos-grpc` | Protocol Buffers (`proto3`) | Biblioteca compartilhada | Contratos `pedido.proto` e `estoque.proto` compartilhados para geração automática dos stubs gRPC. |
| Banco de Dados | PostgreSQL (`bancoufg`) | **Google Cloud SQL** | Persistência relacional real conectada via `postgres-socket-factory` (`--add-cloudsql-instances`), sem dependência de IP fixo. |

---

## 2. Estratégia de Resiliência (Tolerância a Falhas)

1. **Retries Automáticos com Backoff Exponencial (Gateway e Pedidos):**
   - `GrpcResilienceExecutor` (no `api-gateway`) e `chamarEstoqueComRetry` (no `pedido-service`) interceptam erros transitórios gRPC (`UNAVAILABLE`, `DEADLINE_EXCEEDED`, `UNKNOWN`) e executam até **3 tentativas automáticas** dobrando o tempo de espera (`500ms → 1000ms → 2000ms`), registrando cada passo no **Google Cloud Logging**.
2. **Tratamento de Queda e Fallback Gracioso:**
   - Se o `estoque-service` permanecer indisponível após 3 tentativas:
     - `GET /produtos` devolve **HTTP 503 Service Unavailable** estruturado e o Frontend exibe um banner amigável sem travar a loja (mantendo *Minhas Compras* funcionando).
     - `POST /pedidos` ativa o **Fallback** no `pedido-service`, persistindo a compra no PostgreSQL com status **`PENDENTE_ESTOQUE`** para que o pedido do cliente não seja perdido.
3. **Simulação ao vivo no Cloud Run:**
   ```bash
   # Simular queda do estoque-service:
   gcloud run services update estoque-service --region=us-central1 --update-env-vars="SIMULAR_QUEDA=true"
   # Restaurar estoque-service:
   gcloud run services update estoque-service --region=us-central1 --update-env-vars="SIMULAR_QUEDA=false"
   ```

---

## 3. Containerização (Docker Multi-Stage) e Deploy no Cloud Run

Todos os 4 módulos possuem `Dockerfile` próprio com **multi-stage build** (`eclipse-temurin:21-jdk-noble` → `eclipse-temurin:21-jre-noble`), usuário não-root (`10001:10001`), `.dockerignore` restritivo na raiz e `ENTRYPOINT` em forma `exec`.

### Deploy automatizado via Google Cloud Shell

Com o banco `bancoufg` iniciado no Cloud SQL e a VM antiga do Compute Engine desligada/excluída:

```bash
git clone https://github.com/ppauloss/ecommerceUFG-sd.git ~/ecommerceUFG-sd
cd ~/ecommerceUFG-sd

export PROJECT_ID=$(gcloud config get-value project)
export CLOUDSQL_INSTANCE=$(gcloud sql instances describe bancoufg --format='value(connectionName)')
export REGION=$(gcloud sql instances describe bancoufg --format='value(region)')
export REPOSITORY="ecommerce-sd"
export TAG="v1"
export DB_PASSWORD='SUA_SENHA_DO_POSTGRES'

chmod +x scripts/deploy-cloudrun.sh
./scripts/deploy-cloudrun.sh
```

---

## 4. Execução Local (Desenvolvimento com H2)

Pré-requisito: **Java 21 (JDK 21)**.

```bash
./mvnw clean verify
```

Em 4 terminais na raiz do projeto:

```bash
# Terminal 1 — Estoque (:9091)
java -jar estoque-service/target/estoque-service-0.0.1-SNAPSHOT.jar --spring.profiles.active=local

# Terminal 2 — Pedidos (:9090)
java -jar pedido-service/target/pedido-service-0.0.1-SNAPSHOT.jar --spring.profiles.active=local

# Terminal 3 — API Gateway (:8080)
java -jar api-gateway/target/api-gateway-0.0.1-SNAPSHOT.jar

# Terminal 4 — Frontend (:3000)
java -jar frontend/target/frontend-0.0.1-SNAPSHOT.jar
```

Acesse **`http://localhost:3000`** (Login padrão: `aluno` / `123456`).
