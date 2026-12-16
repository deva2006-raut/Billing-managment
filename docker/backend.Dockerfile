# Multi-stage build for SmartBiz Java 21 + Spring Boot Backend
FROM maven:3.9.9-eclipse-temurin-21-alpine AS builder
WORKDIR /app

COPY backend/pom.xml ./pom.xml
RUN mvn -B dependency:go-offline

COPY backend/src ./src
RUN mvn -B package -DskipTests

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S smartbiz && adduser -S smartbiz -G smartbiz
USER smartbiz

COPY --from=builder /app/target/*.jar app.jar

EXPOSE 8080
ENTRYPOINT ["sh", "-c", "exec java -XX:MaxRAMPercentage=65.0 -XX:InitialRAMPercentage=35.0 -XX:+UseSerialGC -Dserver.port=${PORT:-${SERVER_PORT:-8080}} -jar /app/app.jar"]
