FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY taskhub/pom.xml taskhub/mvnw ./
COPY taskhub/.mvn .mvn
COPY taskhub/src src
RUN --mount=type=cache,target=/root/.m2 bash mvnw -B -ntp package -DskipTests

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /build/target/*.jar app.jar
USER 10001:10001
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=4s --start-period=45s CMD curl -fsS http://localhost:8080/actuator/health/readiness || exit 1
ENTRYPOINT ["java","-jar","app.jar"]
