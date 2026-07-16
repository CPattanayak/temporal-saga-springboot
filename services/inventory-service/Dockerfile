# Build context for this Dockerfile is the PROJECT ROOT (see docker-compose.yml),
# because Maven needs the parent/aggregator POMs above this module to resolve
# the reactor (root pom.xml -> services/pom.xml -> services/inventory-service/pom.xml).
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app

# Copy every POM in the reactor first (no source yet) so Docker can cache
# the dependency-resolution layer independently of source code changes.
COPY pom.xml ./pom.xml
COPY services/pom.xml ./services/pom.xml
COPY services/inventory-service/pom.xml ./services/inventory-service/pom.xml
COPY services/payment-service/pom.xml ./services/payment-service/pom.xml
COPY services/shipping-service/pom.xml ./services/shipping-service/pom.xml
COPY temporal-worker/pom.xml ./temporal-worker/pom.xml
COPY api-gateway/pom.xml ./api-gateway/pom.xml

RUN mvn -q -B -pl services/inventory-service -am dependency:go-offline

# Now bring in the actual source and build just this module (+ its
# dependencies in the reactor, via -am, though here there are none).
COPY services/inventory-service/src ./services/inventory-service/src
RUN mvn -q -B -pl services/inventory-service -am package -DskipTests

FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
COPY --from=build /app/services/inventory-service/target/*.jar app.jar
EXPOSE 3002
ENTRYPOINT ["java", "-jar", "app.jar"]
