FROM maven:3.9.9-eclipse-temurin-17 AS builder
WORKDIR /build

COPY api-gateway/pom.xml api-gateway/pom.xml
RUN mvn -f api-gateway/pom.xml dependency:go-offline -B

COPY api-gateway ./api-gateway
RUN mvn -f api-gateway/pom.xml clean package -DskipTests -B

FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*
RUN useradd --system --uid 10001 app && chown app /app
USER app
COPY --from=builder --chown=app:app /build/api-gateway/target/api-gateway.jar app.jar
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "app.jar"]
