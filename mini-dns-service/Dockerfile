FROM openjdk:21-slim

WORKDIR /app

COPY target/mini-dns-service-*.jar app.jar

EXPOSE 8081
EXPOSE 8085

ENTRYPOINT ["java", "-jar", "/app/app.jar"]