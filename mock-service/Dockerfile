FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace

COPY pom.xml ./pom.xml
COPY common/pom.xml ./common/pom.xml
COPY mock-service/pom.xml ./mock-service/pom.xml

RUN mvn -q -N -f pom.xml -DskipTests install
RUN mvn -q -f common/pom.xml -DskipTests dependency:go-offline
RUN mvn -q -f mock-service/pom.xml -DskipTests dependency:go-offline

COPY common ./common
COPY mock-service ./mock-service

RUN mvn -q -f common/pom.xml -DskipTests install
RUN mvn -q -f mock-service/pom.xml -DskipTests package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S appgroup && adduser -S appuser -G appgroup

COPY --from=build /workspace/mock-service/target/mock-service-*.jar app.jar

USER appuser
EXPOSE 8090
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

