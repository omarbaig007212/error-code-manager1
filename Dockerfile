# =============================================================================
# Multi-stage Dockerfile for Error Code Manager
# Stage 1: Build the JAR with Maven
# Stage 2: Run with a minimal JRE image
# =============================================================================

# ---- Stage 1: Build --------------------------------------------------------
FROM eclipse-temurin:17-jdk-alpine AS builder

WORKDIR /build

# Copy Maven wrapper and pom.xml first (layer cache — only re-downloaded when pom changes)
COPY mvnw mvnw.cmd pom.xml ./
COPY .mvn .mvn

# Download dependencies (cached layer unless pom.xml changed)
RUN ./mvnw dependency:go-offline -B

# Copy source code and build the JAR (skip tests for faster Docker builds)
COPY src src
RUN ./mvnw package -DskipTests -B

# ---- Stage 2: Runtime ------------------------------------------------------
FROM eclipse-temurin:17-jre-alpine AS runtime

# Non-root user for security
RUN addgroup -S appgroup && adduser -S appuser -G appgroup

WORKDIR /app

# Copy only the built JAR from the builder stage
COPY --from=builder /build/target/error-code-manager-0.0.1-SNAPSHOT.jar app.jar

# Change ownership to non-root user
RUN chown appuser:appgroup app.jar

USER appuser

# ---- Environment variables (override at runtime via -e or docker-compose) --
# Active Spring profile (use 'prod' for production settings)
ENV SPRING_PROFILES_ACTIVE=default
ENV SERVER_PORT=8080

# JVM tuning: container-aware heap sizing + faster startup flags
ENV JAVA_OPTS="-XX:+UseContainerSupport \
               -XX:MaxRAMPercentage=75.0 \
               -XX:+UseG1GC \
               -Djava.security.egd=file:/dev/./urandom"

# Expose application port
EXPOSE 8080

# Health check — Spring Boot Actuator /health endpoint
HEALTHCHECK --interval=30s --timeout=10s --start-period=40s --retries=3 \
  CMD wget -qO- http://localhost:8080/actuator/health | grep -q '"status":"UP"' || exit 1

# Start the application
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
