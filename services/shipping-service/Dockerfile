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

RUN mvn -q -B -pl services/shipping-service -am dependency:go-offline

COPY services/shipping-service/src ./services/shipping-service/src
RUN mvn -q -B -pl services/shipping-service -am package -DskipTests

FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
COPY --from=build /app/services/shipping-service/target/*.jar app.jar
EXPOSE 3003
ENTRYPOINT ["java", "-jar", "app.jar"]
