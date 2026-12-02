# syntax=docker/dockerfile:1
# Estágio 1 (build): compila apenas contratos-grpc e estoque-service com JDK 21 e Maven Wrapper.
FROM eclipse-temurin:21-jdk-noble AS build
WORKDIR /workspace

COPY mvnw ./
COPY .mvn/wrapper/maven-wrapper.properties .mvn/wrapper/
RUN chmod +x mvnw && ./mvnw -B --version

# Copia todos os POMs para o Maven resolver o agregador multi-módulo.
COPY pom.xml ./
COPY contratos-grpc/pom.xml contratos-grpc/
COPY estoque-service/pom.xml estoque-service/
COPY pedido-service/pom.xml pedido-service/
COPY api-gateway/pom.xml api-gateway/
COPY frontend/pom.xml frontend/

# Copia apenas os códigos necessários para este microsserviço.
COPY contratos-grpc/src contratos-grpc/src
COPY estoque-service/src estoque-service/src

RUN ./mvnw -B -pl estoque-service -am verify

# Estágio 2 (runtime): imagem enxuta só com JRE 21 e usuário sem privilégios de root.
FROM eclipse-temurin:21-jre-noble AS runtime
WORKDIR /app
RUN groupadd --gid 10001 app && useradd --uid 10001 --gid app --no-create-home app
COPY --from=build --chown=10001:10001 /workspace/estoque-service/target/estoque-service-0.0.1-SNAPSHOT.jar /app/app.jar
USER 10001:10001
# No Cloud Run, a variável PORT é injetada automaticamente (8080 por padrão, com HTTP/2 para gRPC).
EXPOSE 9091
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
