FROM maven:3.9.9-eclipse-temurin-17 AS builder
WORKDIR /build

COPY common-lib/pom.xml common-lib/pom.xml
RUN mvn -f common-lib/pom.xml dependency:go-offline -B
COPY common-lib ./common-lib
RUN mvn -f common-lib/pom.xml clean install -DskipTests -B

COPY inventory-service/pom.xml inventory-service/pom.xml
RUN mvn -f inventory-service/pom.xml dependency:go-offline -B
COPY inventory-service ./inventory-service
RUN mvn -f inventory-service/pom.xml clean package -DskipTests -B

FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*
RUN useradd --system --uid 10001 app && chown app /app
USER app
COPY --from=builder --chown=app:app /build/inventory-service/target/inventory-service.jar app.jar
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "app.jar"]
