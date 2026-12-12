# syntax=docker/dockerfile:1.7
#
# Dockerfile ÚNICO para todos os microsserviços Java (multi-stage build).
# Uso:  docker build --build-arg SERVICE=account-service -t payflow/account-service ./backend
#
# Estágio 1 (build): JDK + Maven compilam apenas o serviço pedido e o módulo common (-pl ... -am).
# Estágio 2 (runtime): só a JRE e o .jar — imagem menor e sem ferramentas de compilação.

FROM maven:3.9-eclipse-temurin-21 AS build
ARG SERVICE
WORKDIR /workspace

# 1) POMs primeiro: enquanto eles não mudarem, o Docker reaproveita o cache desta camada.
COPY pom.xml .
COPY common/pom.xml common/
COPY auth-service/pom.xml auth-service/
COPY account-service/pom.xml account-service/
COPY payment-service/pom.xml payment-service/
COPY transaction-service/pom.xml transaction-service/
COPY notification-service/pom.xml notification-service/

# 2) Código-fonte apenas do common e do serviço alvo.
COPY common/src common/src
COPY ${SERVICE}/src ${SERVICE}/src

# Cache do repositório Maven entre builds (BuildKit). Testes rodam no pipeline de CI, não aqui.
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -q -pl ${SERVICE} -am package -DskipTests

FROM eclipse-temurin:21-jre-alpine
ARG SERVICE
WORKDIR /app

# Nunca rodar como root dentro do container.
RUN addgroup -S payflow && adduser -S payflow -G payflow \
    && mkdir -p /app/data && chown payflow:payflow /app/data
USER payflow

COPY --from=build /workspace/${SERVICE}/target/app.jar /app/app.jar

# MaxRAMPercentage: a JVM respeita o limite de memória do container.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
