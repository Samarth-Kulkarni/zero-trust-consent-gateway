# Lightweight JRE runtime using pre-built target JAR
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY gateway-api/target/gateway-api-*.jar app.jar

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
