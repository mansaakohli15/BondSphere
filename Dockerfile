# Multi-stage reproducible build for BondSphere (Java 21 + Maven Wrapper 3.9.16)
FROM eclipse-temurin:21-jdk-jammy AS builder
WORKDIR /app

COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN chmod +x mvnw && ./mvnw -B dependency:go-offline

COPY src src
COPY tests tests
RUN ./mvnw -B clean verify

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app

COPY --from=builder /app/target/bondsphere-0.1.0.jar /app/bondsphere.jar

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/bondsphere.jar"]
CMD ["eval"]
