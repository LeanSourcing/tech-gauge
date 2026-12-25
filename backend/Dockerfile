# syntax=docker/dockerfile:1
# The backend image (Step 53, AUD-12 V1). Built from the repository's backend directory:
#   docker build -t techgauge-backend backend
# Tests are not run here: they need Docker (Testcontainers) and run in CI (Step 54) and with `gradlew build`.

FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace
# The wrapper and the build files first, so that dependencies are downloaded only when they change
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
RUN --mount=type=cache,target=/root/.gradle ./gradlew --no-daemon dependencies > /dev/null
COPY src src
RUN --mount=type=cache,target=/root/.gradle ./gradlew --no-daemon bootJar \
    && rm -f build/libs/*-plain.jar \
    && mv build/libs/*.jar application.jar \
    && java -Djarmode=tools -jar application.jar extract --layers --destination extracted

FROM eclipse-temurin:25-jre
# An unprivileged user without a login shell or home directory
RUN groupadd --system techgauge && useradd --system --gid techgauge --no-create-home --shell /usr/sbin/nologin techgauge
WORKDIR /application
# Layers from the least to the most often changed, so that a code change rebuilds only the last one
COPY --from=build /workspace/extracted/dependencies/ ./
COPY --from=build /workspace/extracted/spring-boot-loader/ ./
COPY --from=build /workspace/extracted/snapshot-dependencies/ ./
COPY --from=build /workspace/extracted/application/ ./
USER techgauge
EXPOSE 8080
# The container's memory limit sets the heap; no secret or environment setting is part of the image (V6)
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"
ENTRYPOINT ["java", "-jar", "application.jar"]
