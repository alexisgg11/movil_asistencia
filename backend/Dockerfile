FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY pom.xml .
COPY src src
RUN mvn -B -DskipTests package

FROM eclipse-temurin:17-jre
RUN apt-get update && apt-get install --no-install-recommends -y fonts-liberation \
    && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=build /src/target/asistencia-qr-api-1.0.0.jar app.jar
ENV SERVER_ADDRESS=0.0.0.0 PORT=8080
EXPOSE 8080
CMD ["java", "-Djava.awt.headless=true", "-XX:MaxRAMPercentage=65", "-jar", "app.jar"]
