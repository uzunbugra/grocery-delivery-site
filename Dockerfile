FROM maven:3.9.11-eclipse-temurin-21 AS build
WORKDIR /project
COPY pom.xml .
COPY src ./src
COPY frontend ./frontend
RUN mvn --batch-mode --no-transfer-progress -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /project/target/grocery-delivery.jar app.jar
# SQLite database (ADR-0001). Mount a named volume here to keep orders and stock between containers.
RUN mkdir -p /app/data && chown 10001:10001 /app/data
ENV DATABASE_PATH=/app/data/grocery.db
VOLUME ["/app/data"]
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
