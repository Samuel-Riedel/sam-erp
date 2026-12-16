# syntax=docker/dockerfile:1
# =============================================================================
# SAM: production image (multi-stage)
#   Stage 1 "build": compiles the jar with the Maven wrapper (JDK, Maven cache).
#   Stage 2 "runtime": only a JRE + the app, run as a non-root user.
#
# Tests are NOT run here: they use Testcontainers, which needs Docker inside the
# build. Run `./mvnw test` before building (they are the gate for every commit).
#
# Build:  docker compose -f docker-compose.prod.yml --env-file .env.prod build
# The base images are multi-arch: the same file builds on the homelab and on the
# Google Cloud e2-micro VM (both amd64) or on an ARM server (arm64).
# =============================================================================

FROM eclipse-temurin:21-jdk AS build
WORKDIR /build

# 1) Dependencies first: this layer is reused while pom.xml does not change.
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q dependency:go-offline

# 2) Source code and package (the CSS and icons are already built and committed).
COPY src/ src/
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q package -DskipTests \
 && cp target/sam-erp-*.jar app.jar \
 && java -Djarmode=tools -jar app.jar extract --layers --launcher --destination extraido


FROM eclipse-temurin:21-jre AS runtime

# Official Honduras time for the whole container (the app also forces it at startup).
ENV TZ=America/Tegucigalpa

# Never run as root inside the container.
RUN groupadd --system sam && useradd --system --gid sam --no-create-home --shell /usr/sbin/nologin sam

WORKDIR /app
# Layers from least to most often changed: a code change only replaces the last one.
COPY --from=build /build/extraido/dependencies/ ./
COPY --from=build /build/extraido/spring-boot-loader/ ./
COPY --from=build /build/extraido/snapshot-dependencies/ ./
COPY --from=build /build/extraido/application/ ./

USER sam
EXPOSE 8080

# MaxRAMPercentage: the heap follows the container's memory limit instead of the VM's total RAM.
# docker-compose.prod.yml overrides it with a fixed -Xmx (JAVA_TOOL_OPTIONS) for the 1 GB VM.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "org.springframework.boot.loader.launch.JarLauncher"]
