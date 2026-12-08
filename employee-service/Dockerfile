
# Stage 1: Build
FROM eclipse-temurin:26-jdk AS build

WORKDIR /workspace

COPY . .

RUN chmod +x ./gradlew && \
    ./gradlew clean bootJar --no-daemon && \
    JAR=$(find build/libs -maxdepth 1 -name '*.jar' ! -name '*-plain.jar' -print -quit) && \
    test -n "$JAR" && \
    cp "$JAR" /workspace/app.jar

# Stage 2: Runtime
FROM eclipse-temurin:26-jre

WORKDIR /app

COPY --from=build /workspace/app.jar app.jar

EXPOSE 8081

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
