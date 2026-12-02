# syntax=docker/dockerfile:1
# Estágio 1 (build): compila contratos-grpc e api-gateway com JDK 21 e executa os testes (verify).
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

# Copia apenas os códigos necessários para o API Gateway.
COPY contratos-grpc/src contratos-grpc/src
COPY api-gateway/src api-gateway/src

RUN ./mvnw -B -pl api-gateway -am verify

# Estágio 2 (runtime): imagem enxuta só com JRE 21 e usuário sem privilégios de root.
FROM eclipse-temurin:21-jre-noble AS runtime
WORKDIR /app
RUN groupadd --gid 10001 app && useradd --uid 10001 --gid app --no-create-home app
COPY --from=build --chown=10001:10001 /workspace/api-gateway/target/api-gateway-0.0.1-SNAPSHOT.jar /app/app.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
