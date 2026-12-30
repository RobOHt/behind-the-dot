# Postgres and the API in one container, with the data already loaded, so that it can sleep and wake quickly.
FROM --platform=$BUILDPLATFORM eclipse-temurin:21-jdk AS build
WORKDIR /src/api
COPY api/gradlew api/settings.gradle.kts api/build.gradle.kts ./
COPY api/gradle gradle
RUN ./gradlew --no-daemon -q dependencies > /dev/null
COPY api/openapi.yaml ./
COPY api/src src
RUN ./gradlew --no-daemon -q bootJar && java -Djarmode=tools -jar build/libs/app.jar extract --destination /app

FROM eclipse-temurin:21-jre AS jre

FROM postgres:18-bookworm
COPY --from=jre /opt/java/openjdk /opt/java
COPY --from=build --chown=postgres /app /app
COPY --chown=postgres data/*.csv.gz /app/data/
COPY --chown=postgres docker/prepare.sh docker/postgres.conf /app/
ENV PATH=/opt/java/bin:$PATH PGDATA=/app/db DATA_DIR=/app/data DATABASE_URL=jdbc:postgresql://127.0.0.1:5432/dot
WORKDIR /app
USER postgres
RUN ./prepare.sh
COPY --chown=postgres docker/start.sh /app/
EXPOSE 8080
ENTRYPOINT ["/app/start.sh"]
