# syntax=docker/dockerfile:1
FROM eclipse-temurin:17-jdk-jammy AS build
WORKDIR /workspace

COPY gradlew ./gradlew
COPY gradle/wrapper ./gradle/wrapper
COPY gradle/libs.versions.toml ./gradle/libs.versions.toml
COPY build-logic ./build-logic
COPY server-build ./server-build
COPY community/build.gradle.kts ./community/build.gradle.kts
COPY community/server-build.gradle.kts ./community/server-build.gradle.kts
COPY community/src ./community/src
COPY server/build.gradle.kts ./server/build.gradle.kts
COPY server/src ./server/src

RUN chmod +x ./gradlew && \
    ./gradlew -p server-build :server:test :server:installDist --no-daemon

FROM eclipse-temurin:17-jre-jammy AS runtime
WORKDIR /app
RUN groupadd --gid 10001 safari && \
    useradd --uid 10001 --gid safari --no-create-home --shell /usr/sbin/nologin safari && \
    mkdir -p /data && chown safari:safari /data && command -v setpriv >/dev/null
COPY --from=build --chown=10001:10001 /workspace/server/build/install/server/ /app/
COPY --chmod=755 server/docker/entrypoint.sh /app/bin/container-entrypoint

ENV BIND_HOST=0.0.0.0 \
    PORT=8080 \
    DATABASE_PATH=/data/community.sqlite \
    TESTER_TOKENS_PATH=/config/testers.json \
    JAVA_OPTS="-XX:MaxRAMPercentage=60.0 -XX:+ExitOnOutOfMemoryError"
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["/app/bin/container-entrypoint"]
