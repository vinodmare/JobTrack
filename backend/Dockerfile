FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B -q -DincludeScope=runtime dependency:go-offline
COPY src ./src
RUN mvn -B -q -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre-alpine
RUN apk add --no-cache curl \
    && addgroup -S -g 10001 jobtrack \
    && adduser -S -D -H -u 10001 -G jobtrack jobtrack \
    && mkdir -p /data/resumes \
    && chown jobtrack:jobtrack /data/resumes
WORKDIR /app
COPY --from=build --chown=jobtrack:jobtrack /app/target/jobtrack-backend-1.0.0.jar app.jar
USER 10001:10001
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=45s --retries=3 CMD curl -fsS http://127.0.0.1:8080/actuator/health || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-Djava.security.egd=file:/dev/./urandom", "-jar", "app.jar"]