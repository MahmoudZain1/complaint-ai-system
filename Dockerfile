FROM maven:3.9-eclipse-temurin-21 AS builder

WORKDIR /app
COPY pom.xml lombok.config ./
RUN --mount=type=cache,target=/root/.m2 mvn dependency:go-offline
COPY src ./src

RUN --mount=type=cache,target=/root/.m2 mvn clean package -DskipTests

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
COPY --from=builder /app/target/*.jar app.jar

EXPOSE 9090
ENTRYPOINT ["java", "-jar", "app.jar"]
