FROM node:22-alpine AS frontend
WORKDIR /app
COPY frontend/package.json ./
RUN npm install --no-audit --no-fund
COPY frontend/ ./
RUN npm run build
FROM maven:3.9-eclipse-temurin-17 AS backend
WORKDIR /app
COPY helpdesk-platform/pom.xml .
COPY helpdesk-platform/src ./src
COPY --from=frontend /app/dist/helpdesk/browser/ ./src/main/resources/static/
RUN mvn -B -DskipTests package
FROM eclipse-temurin:17-jre
WORKDIR /app
RUN groupadd --system app && useradd --system --gid app app
COPY --from=backend /app/target/helpdesk-platform-1.0.0.jar /app/app.jar
USER app
ENV SPRING_PROFILES_ACTIVE=portfolio
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=55 -XX:ActiveProcessorCount=2 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080
ENTRYPOINT ["java","-jar","/app/app.jar"]
