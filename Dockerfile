FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN mkdir /logs && chown 10001:10001 /logs
COPY build/libs/QuickBites-3.0.0-SNAPSHOT.jar app.jar
USER 10001:10001
ENTRYPOINT ["java","-XX:MaxRAMPercentage=70","-jar","/app/app.jar"]
