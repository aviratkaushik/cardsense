# Stage 1: build the jar (tests run in CI, not here)
FROM eclipse-temurin:17-jdk AS build
WORKDIR /app
COPY .mvn .mvn
COPY mvnw pom.xml lombok.config ./
COPY src src
RUN ./mvnw -B -q -DskipTests package

# Stage 2: a small image with only Java and the jar
FROM eclipse-temurin:17-jre
COPY --from=build /app/target/*.jar /app.jar
ENTRYPOINT ["java", "-jar", "/app.jar"]
