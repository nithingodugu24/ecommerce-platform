FROM maven:3.9.6-eclipse-temurin-17 AS builder
WORKDIR /build

COPY api-gateway/pom.xml api-gateway/pom.xml

COPY api-gateway ./api-gateway
RUN mvn -f api-gateway/pom.xml clean package -DskipTests

FROM eclipse-temurin:17-jre
WORKDIR /app
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*
RUN useradd --system --uid 10001 app && chown app /app
USER app
COPY --from=builder /build/api-gateway/target/*.jar app.jar
ENTRYPOINT ["java","-jar","app.jar"]