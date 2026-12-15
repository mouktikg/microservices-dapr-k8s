# Packages the jar built by Gradle; run ./gradlew build first
FROM eclipse-temurin:26-jre

WORKDIR /app

COPY build/libs/app.jar app.jar

EXPOSE 8082

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
