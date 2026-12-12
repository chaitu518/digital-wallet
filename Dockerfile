# ---- Stage 1: build the jar ----
FROM eclipse-temurin:17-jdk AS build
WORKDIR /app
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw     # fix Windows line endings
RUN ./mvnw -q dependency:go-offline              # cache dependencies in their own layer
COPY src src
RUN ./mvnw -q package -DskipTests

# ---- Stage 2: run it on a small image ----
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
ENTRYPOINT ["java", "-jar", "app.jar"]