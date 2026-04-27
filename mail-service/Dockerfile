FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace

COPY pom.xml ./pom.xml
COPY common/pom.xml ./common/pom.xml
COPY mail-service/pom.xml ./mail-service/pom.xml

RUN mvn -q -N -f pom.xml -DskipTests install
RUN mvn -q -f common/pom.xml -DskipTests dependency:go-offline

COPY common ./common
COPY mail-service ./mail-service

RUN mvn -q -f common/pom.xml -DskipTests install
RUN mvn -q -f mail-service/pom.xml -DskipTests package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S appgroup && adduser -S appuser -G appgroup

COPY --from=build /workspace/mail-service/target/mail-service-*.jar app.jar

USER appuser
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
