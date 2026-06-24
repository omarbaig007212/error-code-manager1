# # =============================================================================
# # Error Code Manager — Dockerfile
# #
# # Three-stage build:
# #   1. builder   — Maven compiles the app and downloads dependencies
# #   2. extractor — Spring Boot layertools splits the JAR into cache-friendly layers
# #   3. runtime   — Minimal JRE image with only what the app needs to run
# #
# # Why three stages?
# #   Layertools separates stable dependencies (rarely change, ~50 MB) from your
# #   application code (changes every build, ~200 KB). After the first push, only
# #   the tiny application layer needs to be uploaded/downloaded on each deploy.
# # =============================================================================

# # ── Stage 1: Build ────────────────────────────────────────────────────────────
# FROM eclipse-temurin:21-jdk-alpine AS builder

# WORKDIR /build

# # Copy Maven wrapper + POM first so the dependency download is a cached layer.
# # This layer is only re-executed when pom.xml changes — not on every code change.
# COPY mvnw mvnw.cmd pom.xml ./
# COPY .mvn .mvn
# RUN chmod +x mvnw && ./mvnw dependency:go-offline -B

# # Copy source and build. -DskipTests because tests run against a live server.
# COPY src src
# RUN ./mvnw package -DskipTests -B


# # ── Stage 2: Extract layers ───────────────────────────────────────────────────
# FROM eclipse-temurin:21-jre-alpine AS extractor

# WORKDIR /extracted

# # Wildcard avoids hardcoding the version number (e.g. 0.0.1-SNAPSHOT).
# COPY --from=builder /build/target/*.jar app.jar

# # Split the JAR into four layers ordered by how often they change:
# #   dependencies/           — third-party JARs (stable)
# #   spring-boot-loader/     — Spring Boot launcher classes (stable)
# #   snapshot-dependencies/  — SNAPSHOT JARs (occasionally change)
# #   application/            — your compiled code (changes every build)
# RUN java -Djarmode=layertools -jar app.jar extract


# # ── Stage 3: Runtime ──────────────────────────────────────────────────────────
# FROM eclipse-temurin:21-jre-alpine AS runtime

# # ── Security: create a dedicated non-root user ────────────────────────────────
# RUN addgroup -S appgroup && adduser -S appuser -G appgroup

# # ── H2 data directory ─────────────────────────────────────────────────────────
# # Must be created as root before we switch to appuser so the user owns it.
# # docker-compose mounts a named volume at /data for persistence across restarts.
# RUN mkdir -p /data && chown appuser:appgroup /data

# WORKDIR /app

# # ── Copy layers (most stable first so Docker can cache them) ──────────────────
# COPY --from=extractor --chown=appuser:appgroup /extracted/dependencies/          ./
# COPY --from=extractor --chown=appuser:appgroup /extracted/spring-boot-loader/    ./
# COPY --from=extractor --chown=appuser:appgroup /extracted/snapshot-dependencies/ ./
# COPY --from=extractor --chown=appuser:appgroup /extracted/application/           ./

# # ── Drop privileges ────────────────────────────────────────────────────────────
# USER appuser

# # ── JVM tuning ─────────────────────────────────────────────────────────────────
# # JAVA_TOOL_OPTIONS is automatically picked up by any JVM — no need to reference
# # it explicitly in the ENTRYPOINT (unlike the old JAVA_OPTS convention).
# #
# #   UseContainerSupport    — reads cgroup memory/CPU limits (not host values)
# #   MaxRAMPercentage=75    — cap heap at 75 % of the container's memory limit
# #   InitialRAMPercentage=50— start heap at 50 % to avoid slow ramp-up under load
# #   urandom                — non-blocking entropy source (faster startup in VMs)
# #   jmx.enabled=false      — disable JMX remote management (not needed, reduces attack surface)
# ENV JAVA_TOOL_OPTIONS="\
#   -XX:+UseContainerSupport \
#   -XX:MaxRAMPercentage=75.0 \
#   -XX:InitialRAMPercentage=50.0 \
#   -Djava.security.egd=file:/dev/./urandom \
#   -Dspring.jmx.enabled=false"

# ENV SPRING_PROFILES_ACTIVE=prod

# EXPOSE 8080

# # ── Health check ───────────────────────────────────────────────────────────────
# # Uses GET /api/products — always returns 200 with no auth required.
# # (Actuator is not installed, so /actuator/health would return 404.)
# # start-period=60s gives Spring Boot + H2 time to fully initialise before
# # Docker starts counting failures.
# HEALTHCHECK --interval=30s --timeout=10s --start-period=60s --retries=3 \
#   CMD wget -qO- http://localhost:8080/api/products > /dev/null || exit 1

# # ── Entrypoint — exec form ────────────────────────────────────────────────────
# # Exec form (JSON array) makes Java PID 1 directly.
# # This means docker stop sends SIGTERM straight to Java, which triggers
# # Spring Boot's graceful shutdown — in-flight requests are allowed to finish
# # before the process exits.
# # (The old shell form "sh -c java ..." made sh PID 1 and signals were lost.)
# ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]


# =============================================================================
# Error Code Manager — Dockerfile
#
# Two-stage build (uses a pre-built JAR — no Maven build step):
#   1. extractor — Spring Boot layertools splits the JAR into cache-friendly layers
#   2. runtime   — Minimal JRE image with only what the app needs to run
#
# Why split into layers?
#   Layertools separates stable dependencies (rarely change, ~50 MB) from your
#   application code (changes every build, ~200 KB). After the first push, only
#   the tiny application layer needs to be uploaded/downloaded on each deploy.
#
# NOTE: This expects an already-built jar (e.g. target/*.jar) to exist in the
# build context before running `docker build`. Run `./mvnw package -DskipTests`
# (or your usual build) first.
# =============================================================================

# ── Stage 1: Extract layers ───────────────────────────────────────────────────
FROM eclipse-temurin:21-jre-alpine AS extractor

WORKDIR /extracted

# Wildcard avoids hardcoding the version number (e.g. 0.0.1-SNAPSHOT).
# Adjust the source path if your jar lives somewhere other than target/.
COPY target/*.jar app.jar

# Split the JAR into four layers ordered by how often they change:
#   dependencies/           — third-party JARs (stable)
#   spring-boot-loader/     — Spring Boot launcher classes (stable)
#   snapshot-dependencies/  — SNAPSHOT JARs (occasionally change)
#   application/            — your compiled code (changes every build)
RUN java -Djarmode=layertools -jar app.jar extract


# ── Stage 2: Runtime ──────────────────────────────────────────────────────────
FROM eclipse-temurin:21-jre-alpine AS runtime

# ── Security: create a dedicated non-root user ────────────────────────────────
RUN addgroup -S appgroup && adduser -S appuser -G appgroup

# ── H2 data directory ─────────────────────────────────────────────────────────
# Must be created as root before we switch to appuser so the user owns it.
# docker-compose mounts a named volume at /data for persistence across restarts.
# RUN mkdir -p /data && chown appuser:appgroup /data
RUN mkdir -p /app/data && chown appuser:appgroup /app/data

WORKDIR /app

# ── Copy layers (most stable first so Docker can cache them) ──────────────────
COPY --from=extractor --chown=appuser:appgroup /extracted/dependencies/          ./
COPY --from=extractor --chown=appuser:appgroup /extracted/spring-boot-loader/    ./
COPY --from=extractor --chown=appuser:appgroup /extracted/snapshot-dependencies/ ./
COPY --from=extractor --chown=appuser:appgroup /extracted/application/           ./

# ── Drop privileges ────────────────────────────────────────────────────────────
USER appuser

# ── JVM tuning ─────────────────────────────────────────────────────────────────
# JAVA_TOOL_OPTIONS is automatically picked up by any JVM — no need to reference
# it explicitly in the ENTRYPOINT (unlike the old JAVA_OPTS convention).
#
#   UseContainerSupport    — reads cgroup memory/CPU limits (not host values)
#   MaxRAMPercentage=75    — cap heap at 75 % of the container's memory limit
#   InitialRAMPercentage=50— start heap at 50 % to avoid slow ramp-up under load
#   urandom                — non-blocking entropy source (faster startup in VMs)
#   jmx.enabled=false      — disable JMX remote management (not needed, reduces attack surface)
ENV JAVA_TOOL_OPTIONS="\
  -XX:+UseContainerSupport \
  -XX:MaxRAMPercentage=75.0 \
  -XX:InitialRAMPercentage=50.0 \
  -Djava.security.egd=file:/dev/./urandom \
  -Dspring.jmx.enabled=false"

ENV SPRING_PROFILES_ACTIVE=prod

EXPOSE 8080

# ── Health check ───────────────────────────────────────────────────────────────
# Uses GET /api/products — always returns 200 with no auth required.
# (Actuator is not installed, so /actuator/health would return 404.)
# start-period=60s gives Spring Boot + H2 time to fully initialise before
# Docker starts counting failures.
HEALTHCHECK --interval=30s --timeout=10s --start-period=60s --retries=3 \
  CMD wget -qO- http://localhost:8080/api/products > /dev/null || exit 1

# ── Entrypoint — exec form ────────────────────────────────────────────────────
# Exec form (JSON array) makes Java PID 1 directly.
# This means docker stop sends SIGTERM straight to Java, which triggers
# Spring Boot's graceful shutdown — in-flight requests are allowed to finish
# before the process exits.
# (The old shell form "sh -c java ..." made sh PID 1 and signals were lost.)
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]