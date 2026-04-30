# syntax=docker/dockerfile:1.7
# ── Stage 1: Build ───────────────────────────────────────────────────────────
FROM maven:3.9-eclipse-temurin-21 AS builder
WORKDIR /build

# Copy parent POM and module POMs first (better layer caching)
COPY pom.xml .
COPY common/pom.xml common/pom.xml
COPY auth-service/pom.xml auth-service/pom.xml

# Install parent and pre-resolve module dependencies without requiring all sibling modules
RUN --mount=type=cache,target=/root/.m2 mvn -q -N -f pom.xml -DskipTests install
RUN --mount=type=cache,target=/root/.m2 mvn -q -f common/pom.xml -DskipTests dependency:go-offline

# Copy module sources and build only the required modules
COPY common common
COPY auth-service auth-service
RUN --mount=type=cache,target=/root/.m2 mvn -q -f common/pom.xml -DskipTests install
RUN --mount=type=cache,target=/root/.m2 mvn -q -f auth-service/pom.xml -DskipTests dependency:go-offline
RUN --mount=type=cache,target=/root/.m2 mvn -q -f auth-service/pom.xml -DskipTests package

# ── Stage 2: Runtime ─────────────────────────────────────────────────────────
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

# Non-root user for security
RUN addgroup -S appgroup && adduser -S appuser -G appgroup
USER appuser

COPY --from=builder /build/auth-service/target/auth-service-*.jar app.jar

EXPOSE 8081

ENTRYPOINT ["java", "-jar", "app.jar"]
