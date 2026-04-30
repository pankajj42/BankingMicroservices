# syntax=docker/dockerfile:1.7
FROM maven:3.9-eclipse-temurin-21 AS builder
WORKDIR /workspace

COPY pom.xml ./pom.xml
COPY api-gateway/pom.xml ./api-gateway/pom.xml

RUN --mount=type=cache,target=/root/.m2 mvn -q -N -f pom.xml -DskipTests install
RUN --mount=type=cache,target=/root/.m2 mvn -q -f api-gateway/pom.xml -DskipTests dependency:go-offline

COPY api-gateway ./api-gateway

RUN --mount=type=cache,target=/root/.m2 mvn -q -f api-gateway/pom.xml -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=builder /workspace/api-gateway/target/api-gateway-*.jar /app/app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

