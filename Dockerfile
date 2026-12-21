# Multi-stage build for ENMS 2.0 (Java 21 LTS, standalone without Packet Tracer JAR)
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn -B -DskipTests package dependency:copy-dependencies -DincludeScope=runtime -DoutputDirectory=/app/target/libs \
    && mkdir -p /app/target/javafx \
    && mv /app/target/libs/javafx-*.jar /app/target/javafx/

FROM eclipse-temurin:21-jre
WORKDIR /app

# JavaFX native runtime dependencies + Xvfb for headless/X11 container runs
RUN apt-get update && apt-get install -y --no-install-recommends \
    libgtk-3-0 libgl1 libglu1-mesa libxrender1 libxtst6 libxi6 xvfb \
    && rm -rf /var/lib/apt/lists/*

COPY --from=build /app/target/enms-1.0.0-SNAPSHOT.jar /app/enms.jar
COPY --from=build /app/target/libs /app/libs
COPY --from=build /app/target/javafx /app/javafx

ENV ENMS_PT_ENABLED=false \
    ENMS_DB_URL="jdbc:mysql://mysql:3306/enterprise_network_db?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC" \
    ENMS_DB_USER=enms \
    ENMS_AI_URL="http://ai-service:8000"

ENTRYPOINT ["xvfb-run", "-a", "java", "--module-path", "/app/javafx", "--add-modules", "javafx.controls,javafx.fxml", "-cp", "/app/enms.jar:/app/libs/*", "com.enterprise.enms.MainApp"]
