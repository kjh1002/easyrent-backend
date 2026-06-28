FROM eclipse-temurin:21-jre
COPY *.jar app.jar
ENTRYPOINT ["java", "-jar", "app.jar"]
