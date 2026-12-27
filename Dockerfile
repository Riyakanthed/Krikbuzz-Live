# Single-origin production Dockerfile for Render / Railway:
# Serves the React PWA, REST API (/api/**), and native WebSocket (/ws) on ONE public URL.

# Stage 1: Build React + Vite frontend
FROM node:22-alpine AS frontend-build
WORKDIR /frontend
COPY frontend/package*.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

# Stage 2: Build Spring Boot backend with React bundle embedded in classpath:/static
FROM maven:3.9.9-eclipse-temurin-21 AS backend-build
WORKDIR /backend
COPY backend/pom.xml ./
RUN mvn -q -B dependency:go-offline
COPY backend/src ./src
COPY --from=frontend-build /frontend/dist ./src/main/resources/static
RUN mvn -q -B -DskipTests package

# Stage 3: Minimal Java 21 runtime
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=backend-build /backend/target/krikbuzz-live-backend-1.0.0.jar app.jar
ENV PORT=8080
EXPOSE 8080
ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=75.0", "-jar", "app.jar"]
