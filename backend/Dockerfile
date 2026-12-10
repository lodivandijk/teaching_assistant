# See docs/technical-spec.md §6 — built and run via docker-compose.yml at
# the project root, reachable only via Tailscale.
#
# One container: the React client is built first and copied into Spring
# Boot's static resources, so the app serves both the UI and /api on :8080.
# Build context is the repository root (see docker-compose.yml).

FROM node:22-alpine AS client
WORKDIR /client
COPY client/package.json client/package-lock.json ./
RUN npm ci
COPY client/ ./
RUN npm run build

FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY backend/gradlew backend/settings.gradle.kts backend/build.gradle.kts ./
COPY backend/gradle ./gradle
RUN ./gradlew --version
COPY backend/src ./src
COPY --from=client /client/dist ./src/main/resources/static
RUN ./gradlew bootJar --no-daemon

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/build/libs/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
