# syntax=docker/dockerfile:1.7
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace

COPY pom.xml ./pom.xml
COPY common/pom.xml ./common/pom.xml
COPY ledger-service/pom.xml ./ledger-service/pom.xml

RUN --mount=type=cache,target=/root/.m2 mvn -q -N -f pom.xml -DskipTests install
RUN --mount=type=cache,target=/root/.m2 mvn -q -f common/pom.xml -DskipTests dependency:go-offline

COPY common ./common
COPY ledger-service ./ledger-service

RUN --mount=type=cache,target=/root/.m2 mvn -q -f common/pom.xml -DskipTests install
RUN --mount=type=cache,target=/root/.m2 mvn -q -f ledger-service/pom.xml -DskipTests dependency:go-offline
RUN --mount=type=cache,target=/root/.m2 mvn -q -f ledger-service/pom.xml -DskipTests package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S appgroup && adduser -S appuser -G appgroup

COPY --from=build /workspace/ledger-service/target/ledger-service-*.jar app.jar

USER appuser
EXPOSE 8083
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

