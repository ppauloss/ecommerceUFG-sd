# TechStore — E-Commerce Distribuído (Spring Boot, gRPC, JWT e PostgreSQL)

Trabalho prático de **Sistemas Distribuídos** implementando uma arquitetura de microsserviços completa com:
- **Frontend Web (`frontend` - porta `3000`)**: Loja virtual interativa com vitrine de produtos, carrinho de compras, checkout, histórico de compras com valores reais e alternância de tema (Dark/Light mode). Comunica-se **exclusivamente** com o API Gateway via HTTP/JSON.
- **API Gateway (`api-gateway` - porta `8080`)**: Ponto único de entrada da aplicação com autenticação **JWT (HS256 / Bearer Token)** via Spring Security OAuth2 Resource Server, validação de payload JSON (`@Valid` / Bean Validation) e tradução de protocolo JSON ➔ gRPC/Protobuf.
- **Microsserviço de Pedidos (`pedido-service` - porta `9090`)**: Servidor gRPC que orquestra a reserva/baixa de estoque chamando o `estoque-service` via gRPC e persiste os pedidos e valores pagos na tabela `pedidos` do PostgreSQL via Spring Data JPA.
- **Microsserviço de Estoque/Catálogo (`estoque-service` - porta `9091`)**: Servidor gRPC responsável pelo catálogo de produtos, preços e baixa transacional de estoque na tabela `produtos` do PostgreSQL via Spring Data JPA.
- **Contratos Compartilhados (`contratos-grpc`)**: Definições Protocol Buffers (`pedido.proto` e `estoque.proto`) e geração automática de classes e stubs gRPC.

---

## 1. Arquitetura do Sistema

![Arquitetura de Microsserviços TechStore](./arquitetura.svg)

### Passo a passo do fluxo de uma compra (etapas ① a ⑤ do diagrama):
1. **① Frontend ➔ API Gateway (`HTTP/JSON + Bearer JWT` na porta `:8080`)**: O cliente finaliza o carrinho na loja (`:3000`) e o Frontend envia a requisição REST exclusivamente para o Gateway.
2. **② API Gateway ➔ Microsserviços (`gRPC / Protobuf` nas portas `:9090` e `:9091`)**: O Gateway valida o Token JWT (`401` se ausente/inválido), valida os campos do JSON com `@Valid` (`400` se inválido), converte o JSON para mensagem binária Protobuf e aciona o `pedido-service` (`:9090`).
3. **③ Comunicação entre Microsserviços (`pedido-service` ➔ `estoque-service` via gRPC `:9091`)**: O `pedido-service` chama o método remoto `ReservarEstoque` no `estoque-service`.
4. **④ Baixa no Banco (`estoque-service` ➔ Tabela `produtos`)**: O `estoque-service` verifica a disponibilidade e desconta a quantidade diretamente na tabela `produtos` do PostgreSQL via JPA/Hibernate.
5. **⑤ Registro da Compra (`pedido-service` ➔ Tabela `pedidos`)**: Com a confirmação e o preço unitário retornados pelo estoque, o `pedido-service` calcula o valor total e grava o pedido (`ACEITO` ou `REJEITADO`) na tabela `pedidos` do PostgreSQL, respondendo `201 Created` até o Frontend.

---

## 2. Rotas HTTP do API Gateway (`:8080`)

| Método e Rota | Autenticação | Descrição | Códigos HTTP |
|---|---|---|---|
| `POST /auth/login` | Pública | Valida credenciais (`aluno` / `123456`) e emite o token JWT assinado com `HS256` | `200 OK`, `400 Bad Request`, `401 Unauthorized` |
| `GET /produtos` | `Bearer <JWT>` | Consulta catálogo e estoque real via gRPC (`ListarProdutos`) | `200 OK`, `401 Unauthorized` |
| `POST /produtos` | `Bearer <JWT>` | Cadastra novo produto ou adiciona estoque via gRPC (`CadastrarProduto`) | `201 Created`, `400 Bad Request`, `401 Unauthorized` |
| `GET /pedidos` | `Bearer <JWT>` | Lista histórico de compras e valores pagos via gRPC (`ListarPedidos`) | `200 OK`, `401 Unauthorized` |
| `POST /pedidos` | `Bearer <JWT>` | Cria pedido via gRPC (`CriarPedido`), aciona reserva no estoque e persiste no banco | `201 Created`, `400 Bad Request`, `401 Unauthorized` |

---

## 3. Como Compilar e Executar Localmente

Pré-requisito: **Java 21 (JDK 21)**.

Na raiz do projeto, compile e gere os pacotes executáveis:

```bash
./mvnw clean package
```

Abra 4 terminais na raiz do projeto e inicie os serviços:

**Terminal 1 — Microsserviço de Estoque (`:9091`):**
```bash
java -jar estoque-service/target/estoque-service-0.0.1-SNAPSHOT.jar --spring.profiles.active=local
```

**Terminal 2 — Microsserviço de Pedidos (`:9090`):**
```bash
java -jar pedido-service/target/pedido-service-0.0.1-SNAPSHOT.jar --spring.profiles.active=local
```

**Terminal 3 — API Gateway (`:8080`):**
```bash
java -jar api-gateway/target/api-gateway-0.0.1-SNAPSHOT.jar
```

**Terminal 4 — Frontend Web (`:3000`):**
```bash
java -jar frontend/target/frontend-0.0.1-SNAPSHOT.jar
```

Acesse a loja no navegador em: **`http://localhost:3000`** (Login: `aluno` / `123456`).

---

## 4. Como Executar no Google Cloud Platform (Compute Engine + Cloud SQL PostgreSQL)

### 4.1. Na VM de Estoque (`estoque-service`)
```bash
export DB_URL='jdbc:postgresql://IP_PUBLICO_DO_BANCO:5432/postgres?sslmode=require'
export DB_USER='postgres'
export DB_PASSWORD='SENHA_DO_BANCO'
java -jar estoque-service/target/estoque-service-0.0.1-SNAPSHOT.jar
```

### 4.2. Na VM de Pedidos (`pedido-service`)
```bash
export DB_URL='jdbc:postgresql://IP_PUBLICO_DO_BANCO:5432/postgres?sslmode=require'
export DB_USER='postgres'
export DB_PASSWORD='SENHA_DO_BANCO'
java -jar pedido-service/target/pedido-service-0.0.1-SNAPSHOT.jar \
  --spring.grpc.client.channel.estoque.target=static://IP_INTERNO_DO_ESTOQUE:9091
```

### 4.3. Na VM do Gateway e Frontend (`api-gateway` + `frontend`)
```bash
java -jar api-gateway/target/api-gateway-0.0.1-SNAPSHOT.jar \
  --spring.grpc.client.channel.pedidos.target=static://IP_INTERNO_DOS_PEDIDOS:9090 \
  --spring.grpc.client.channel.estoque.target=static://IP_INTERNO_DO_ESTOQUE:9091
```
E em outro terminal na mesma VM (ou em segundo plano):
```bash
java -jar frontend/target/frontend-0.0.1-SNAPSHOT.jar
```
