FROM eclipse-temurin:21-jre-alpine AS extractor

WORKDIR /extracted

COPY target/*.jar app.jar

RUN java -Djarmode=layertools -jar app.jar extract


# ── Stage 2: Runtime 
FROM eclipse-temurin:21-jre-alpine AS runtime

RUN addgroup -S appgroup && adduser -S appuser -G appgroup

# ── H2 data directory ─────────────────────────────────────────────────────────
RUN mkdir -p /app/data && chown appuser:appgroup /app/data

WORKDIR /app

COPY --from=extractor --chown=appuser:appgroup /extracted/dependencies/          ./
COPY --from=extractor --chown=appuser:appgroup /extracted/spring-boot-loader/    ./
COPY --from=extractor --chown=appuser:appgroup /extracted/snapshot-dependencies/ ./
COPY --from=extractor --chown=appuser:appgroup /extracted/application/           ./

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