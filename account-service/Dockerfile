# syntax=docker/dockerfile:1.7
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace

COPY pom.xml ./pom.xml
COPY common/pom.xml ./common/pom.xml
COPY account-service/pom.xml ./account-service/pom.xml

RUN --mount=type=cache,target=/root/.m2 mvn -q -N -f pom.xml -DskipTests install
RUN --mount=type=cache,target=/root/.m2 mvn -q -f common/pom.xml -DskipTests dependency:go-offline

COPY common ./common
COPY account-service ./account-service

RUN --mount=type=cache,target=/root/.m2 mvn -q -f common/pom.xml -DskipTests install
RUN --mount=type=cache,target=/root/.m2 mvn -q -f account-service/pom.xml -DskipTests dependency:go-offline
RUN --mount=type=cache,target=/root/.m2 mvn -q -f account-service/pom.xml -DskipTests package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S appgroup && adduser -S appuser -G appgroup

COPY --from=build /workspace/account-service/target/account-service-*.jar app.jar

USER appuser
EXPOSE 8082
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

