FROM gradle:9.9-jdk21 AS build
WORKDIR /workspace
COPY . .
RUN gradle :gateway-service:bootJar --no-daemon

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /workspace/gateway-service/build/libs/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
