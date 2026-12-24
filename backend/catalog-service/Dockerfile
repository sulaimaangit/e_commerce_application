FROM gradle:9.9-jdk21 AS build
WORKDIR /workspace
COPY . .
RUN set -eux; \
    gradle :catalog-service:bootJar --no-daemon; \
    java -Djarmode=tools -jar "$(find catalog-service/build/libs -maxdepth 1 -type f -name 'catalog-service-*.jar' ! -name '*-plain.jar' -print -quit)" extract --layers --launcher --destination extracted

FROM eclipse-temurin:25-jre-alpine
WORKDIR /app
RUN addgroup -S spring && adduser -S spring -G spring && mkdir -p /logs && chown spring:spring /logs
COPY --from=build --chown=spring:spring /workspace/extracted/dependencies/ ./
COPY --from=build --chown=spring:spring /workspace/extracted/spring-boot-loader/ ./
COPY --from=build --chown=spring:spring /workspace/extracted/snapshot-dependencies/ ./
COPY --from=build --chown=spring:spring /workspace/extracted/application/ ./
USER spring
ENV SERVER_PORT=8082
EXPOSE 8082
HEALTHCHECK --interval=15s --timeout=5s --retries=10 --start-period=60s CMD wget -q --spider "http://127.0.0.1:${SERVER_PORT}/actuator/health" || exit 1
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
