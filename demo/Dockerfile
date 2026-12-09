FROM maven:3.9.9-eclipse-temurin-17 AS build

WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn -B clean package

FROM eclipse-temurin:17-jre

WORKDIR /app
COPY --from=build /app/target/demo-1.0-SNAPSHOT.jar /app/worker.jar
ENTRYPOINT ["java", "-jar", "/app/worker.jar"]
