# Build context for this Dockerfile is the PROJECT ROOT (see docker-compose.yml).
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app

COPY pom.xml ./pom.xml
COPY services/pom.xml ./services/pom.xml
COPY services/inventory-service/pom.xml ./services/inventory-service/pom.xml
COPY services/payment-service/pom.xml ./services/payment-service/pom.xml
COPY services/shipping-service/pom.xml ./services/shipping-service/pom.xml
COPY temporal-worker/pom.xml ./temporal-worker/pom.xml
COPY api-gateway/pom.xml ./api-gateway/pom.xml

RUN mvn -q -B -pl api-gateway -am dependency:go-offline

COPY api-gateway/src ./api-gateway/src
RUN mvn -q -B -pl api-gateway -am package -DskipTests

FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
COPY --from=build /app/api-gateway/target/*.jar app.jar
EXPOSE 3000
ENTRYPOINT ["java", "-jar", "app.jar"]
