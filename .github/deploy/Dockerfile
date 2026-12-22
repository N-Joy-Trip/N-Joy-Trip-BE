FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --chown=65532:65532 app.jar app.jar
USER 65532:65532
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
