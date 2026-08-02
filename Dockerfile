# ---------- build stage ----------
FROM eclipse-temurin:21-jdk AS build

WORKDIR /workspace

# Сначала только файлы сборки — слой с зависимостями кэшируется отдельно.
COPY gradlew gradlew.bat settings.gradle build.gradle ./
COPY gradle ./gradle
RUN chmod +x ./gradlew && ./gradlew --no-daemon dependencies --quiet || true

COPY src ./src

# Тесты используют Testcontainers и требуют Docker, поэтому в образе
# они не запускаются: ./gradlew test выполняется отдельно, на CI или локально.
RUN ./gradlew --no-daemon clean installDist -x test

# ---------- runtime stage ----------
FROM eclipse-temurin:21-jre

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*

RUN useradd --system --create-home --uid 10001 taskservice

WORKDIR /app

COPY --from=build /workspace/build/install/task-service ./
COPY src/main/resources/config.yml ./config.yml

RUN chown -R taskservice:taskservice /app
USER taskservice

# Пароли и другие секреты в образ не зашиваются: они приходят через
# переменные окружения (см. .env.example).
EXPOSE 8080 8081

ENTRYPOINT ["/app/bin/task-service"]
CMD ["server", "/app/config.yml"]
