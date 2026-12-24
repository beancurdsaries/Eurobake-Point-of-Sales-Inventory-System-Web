# syntax=docker/dockerfile:1.7
# One Dockerfile for the three Spring Boot services:
#   docker build --build-arg SERVICE=sales-service -t eurobake/sales-service .
ARG SERVICE=auth-service

FROM maven:3.10.2-eclipse-temurin-27 AS build
ARG SERVICE
WORKDIR /src
# POMs first, so dependency downloads stay cached until a POM changes.
COPY .mvn .mvn
COPY mvnw pom.xml ./
COPY common/pom.xml common/
COPY auth-service/pom.xml auth-service/
COPY inventory-service/pom.xml inventory-service/
COPY sales-service/pom.xml sales-service/
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -pl ${SERVICE} -am dependency:go-offline -DexcludeArtifactIds=eurobake-common
COPY common/src common/src
COPY ${SERVICE}/src ${SERVICE}/src
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -pl ${SERVICE} -am package -DskipTests -Djacoco.skip=true \
 && mkdir /app && cp ${SERVICE}/target/${SERVICE}-*.jar /app/app.jar \
 && cd /app && java -Djarmode=tools -jar app.jar extract --layers --launcher --destination layers

FROM eclipse-temurin:21-jre-alpine
ARG SERVICE
LABEL org.opencontainers.image.title="eurobake-${SERVICE}" \
      org.opencontainers.image.source="https://github.com/beancurdsaries/Eurobake-Point-of-Sales-Inventory-System-Web"
RUN addgroup -S -g 10001 eurobake && adduser -S -u 10001 -G eurobake -H eurobake
WORKDIR /app
# Layers ordered from least to most often changed: dependencies, launcher, snapshots, our code.
COPY --from=build /app/layers/dependencies/ ./
COPY --from=build /app/layers/spring-boot-loader/ ./
COPY --from=build /app/layers/snapshot-dependencies/ ./
COPY --from=build /app/layers/application/ ./
USER 10001:10001
ENV PORT=8080 \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError" \
    LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=3s --start-period=60s --retries=5 \
  CMD wget -qO- "http://127.0.0.1:${PORT}/actuator/health/readiness" >/dev/null || exit 1
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
