FROM node:22-alpine AS frontend
WORKDIR /app
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run format:check && npm run build
FROM maven:3.9-eclipse-temurin-17 AS backend
WORKDIR /app
COPY deploy/fetch-model.sh /tmp/fetch-model.sh
RUN sh /tmp/fetch-model.sh /opt/model
COPY helpdesk-platform/pom.xml .
COPY helpdesk-platform/src ./src
COPY --from=frontend /app/dist/helpdesk/browser/ ./src/main/resources/static/
RUN mvn -B -DskipTests package
FROM eclipse-temurin:17-jre
WORKDIR /app
RUN apt-get update && apt-get install -y --no-install-recommends redis-server && rm -rf /var/lib/apt/lists/*
COPY --from=backend /opt/model /opt/model
COPY deploy/start.sh /app/start.sh
ENV HELPDESK_MODEL_PATH=/opt/model HELPDESK_INVESTIGATIONS_CACHE=true
RUN groupadd --system app && useradd --system --gid app app
COPY --from=backend /app/target/helpdesk-platform-1.0.0.jar /app/app.jar
USER app
ENV SPRING_PROFILES_ACTIVE=portfolio
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=55 -XX:ActiveProcessorCount=2 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080
ENTRYPOINT ["sh","/app/start.sh"]
