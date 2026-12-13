FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml ./
COPY domain/pom.xml domain/pom.xml
COPY application/pom.xml application/pom.xml
COPY domain/src domain/src
COPY application/src application/src
# Verification, including PostgreSQL tests, is mandatory in CI before CD.
RUN mvn -B -ntp package -Dmaven.test.skip=true

FROM eclipse-temurin:21-jre
RUN useradd --system --create-home app
WORKDIR /app
COPY --from=build --chown=app:app /build/application/target/application-0.0.1-SNAPSHOT.jar app.jar
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
