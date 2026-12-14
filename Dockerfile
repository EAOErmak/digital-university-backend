FROM eclipse-temurin:21-jdk AS build
WORKDIR /build
COPY gradlew ./
COPY gradle gradle
COPY settings.gradle build.gradle ./
COPY domain/build.gradle domain/build.gradle
COPY application/build.gradle application/build.gradle
COPY domain/src domain/src
COPY application/src application/src
RUN chmod +x gradlew
# PostgreSQL tests are mandatory in CI; image packaging needs no database.
RUN ./gradlew --no-daemon :application:bootJar

FROM eclipse-temurin:21-jre
RUN useradd --system --create-home app
WORKDIR /app
COPY --from=build --chown=app:app /build/application/build/libs/digital-university.jar app.jar
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
