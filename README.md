# task-service

Сервис фоновых заданий на Dropwizard 5 (Jetty 12, Jakarta EE 10), PostgreSQL,
JDBI3 и нативном WebSocket API Jetty 12.

Spring, Lombok, Hibernate/JPA и DI-фреймворки не используются. Все зависимости
собираются вручную в `TaskServiceApplication.run()`.

## 1. Архитектура

```
HTTP (8080)                          Admin (8081)
   |                                     |
   |  Jersey resources (stateless)       |  healthcheck, metrics, tasks
   |     UserResource, JobResource       |
   v                                     v
services: UserService, JobService, JobExecutionService
   |                 |
   |                 +--> ThreadPoolExecutor (fixed pool + ArrayBlockingQueue + AbortPolicy)
   |                            |
   |                            +--> JobEventPublisher --> WebSocketSessionRegistry --> /ws/jobs
   v
db: UserDao, SessionDao, JobDao (JDBI SQL Object)
   |
   v
PostgreSQL  (единственный источник истины по состоянию задания)
```

Ключевые решения:

* **Состояние задания живет только в PostgreSQL.** Resource-классы stateless,
  в памяти состояние заданий не дублируется.
* **Переходы статусов гарантируются БД.** Каждый переход — условный `UPDATE`
  с `WHERE id = :id AND user_id = :userId AND status = :expectedStatus`.
  Ноль обновленных строк означает, что переход невозможен.
* **Изоляция пользователей на уровне SQL.** DAO-методы фильтруют по `user_id`
  в запросе; объект не загружается с последующей проверкой владельца в Java.
  Чужое задание возвращает 404, а не 403.
* **UUID генерирует приложение** (`UUID.randomUUID()`), не PostgreSQL.
* **WebSocket-события маршрутизируются по `user_id`** через реестр
  `ConcurrentHashMap<UUID, Set<JobEventSink>>`; доставить событие чужой сессии
  структурно невозможно.
* **Аутентификация** — opaque token (32 случайных байта, `SecureRandom`),
  хранится в `user_sessions`. JWT не используется. Пароли хэшируются BCrypt
  (`at.favre.lib:bcrypt`, cost 12).

### Структура пакетов

| Пакет | Назначение |
|---|---|
| `one.vpl.taskservice` | Application, Configuration, JobExecutorFactory |
| `one.vpl.taskservice.api` | DTO и единый формат ошибок + ExceptionMapper'ы |
| `one.vpl.taskservice.auth` | BCrypt, генерация токенов, проверка `Authorization` |
| `one.vpl.taskservice.core` | Доменные модели, статусы и переходы |
| `one.vpl.taskservice.db` | JDBI SQL Object DAO и явные RowMapper'ы |
| `one.vpl.taskservice.resources` | Jersey-ресурсы |
| `one.vpl.taskservice.services` | Прикладная логика и пул исполнителей |
| `one.vpl.taskservice.websocket` | Реестр сессий, creator, endpoint, publisher |
| `one.vpl.taskservice.health` | Health check PostgreSQL |

### Версии

| Компонент | Версия |
|---|---|
| Java | 21 |
| Dropwizard (`dropwizardVersion`) | 5.0.1 |
| Jetty (`jettyVersion`, WebSocket-модули) | 12.1.5 (EE10) |
| PostgreSQL JDBC | 42.7.5 |
| at.favre.lib:bcrypt | 0.10.2 |
| JUnit Jupiter | 5.11.4 |
| Testcontainers | 1.20.6 |
| Mockito | 5.14.2 |

Версии Jersey, Jackson, JDBI3, Liquibase и Metrics не задаются вручную — они
приходят из `io.dropwizard:dropwizard-dependencies:5.0.1`, чтобы модули
не смешивались.

## 2. Требования

* JDK 21
* Docker (нужен для `docker compose` и для тестов на Testcontainers)
* Локально установленный PostgreSQL **не требуется**

## 3. Локальный запуск PostgreSQL

```bash
docker run --name task-service-postgres \
  -e POSTGRES_DB=taskservice \
  -e POSTGRES_USER=taskservice \
  -e POSTGRES_PASSWORD=taskservice \
  -p 5433:5432 -d postgres:16-alpine
```

Порт хоста выбран 5433, потому что 5432 обычно уже занят другим локальным
PostgreSQL. Значения по умолчанию в `config.yml` рассчитаны именно на этот
вариант (`jdbc:postgresql://localhost:5433/taskservice`) и переопределяются
переменными окружения `DB_URL`, `DB_USER`, `DB_PASSWORD`.

### Порты: хост против compose-сети

Проброс `ports: "5433:5432"` действует только для обращений с хоста. Внутри
compose-сети сервисы общаются по имени сервиса и по внутреннему порту, поэтому
адрес БД там всегда `postgres:5432`.

| Откуда запускается приложение | DB_URL |
|---|---|
| контейнеры `app` и `migrations` | `jdbc:postgresql://postgres:5432/taskservice` |
| хост: IDE, `./gradlew run`, `bin/task-service` | `jdbc:postgresql://localhost:5433/taskservice` |
| тесты (Testcontainers) | порт назначается автоматически, настраивать не нужно |

Переменные `DB_URL`, `DB_USER`, `DB_PASSWORD` из `.env` подставляются
**в контейнеры**, поэтому указывать в `.env` адрес `localhost` нельзя: для
контейнера приложения `localhost` — это он сам. Хостовый адрес задается
отдельно: в run-конфигурации IDE или через `export DB_URL=...` в терминале.

Порты хоста настраиваются переменными `POSTGRES_HOST_PORT`, `APP_HOST_PORT`
и `ADMIN_HOST_PORT` (см. `.env.example`); внутренние порты не меняются.

### Имена контейнеров

Имя compose-проекта зафиксировано верхнеуровневым `name: task-service`, а
контейнерам заданы явные имена: `dbpg-taskservice`, `migrate-taskservice`,
`app-taskservice` (переопределяются переменными `*_CONTAINER_NAME`).

```bash
docker exec -it dbpg-taskservice psql -U taskservice -d taskservice
docker logs -f app-taskservice
```

Важно: `container_name` не участвует в адресации между сервисами — они
обращаются друг к другу по имени сервиса (`postgres`), которое Compose
добавляет сетевым алиасом. Переименование контейнера `DB_URL` не ломает.

Ограничение фиксированных имён: имя контейнера уникально в пределах хоста,
поэтому нельзя поднять два экземпляра этого стека одновременно (например,
через `docker compose -p other up`) и не работает `--scale` для этих сервисов.
Если такое понадобится — переопределите `*_CONTAINER_NAME` в `.env` или
уберите `container_name`.

Все сервисы подключены к явно объявленной сети `task-service` (bridge).
Фиксированная подсеть через `ipam` оставлена закомментированной в
`docker-compose.yml` — она нужна только при конфликте дефолтного пула Docker
с VPN или другим проектом.

## 4. Сборка

```bash
./gradlew clean build          # компиляция + тесты
./gradlew clean test           # только тесты
./gradlew installDist          # дистрибутив в build/install/task-service
```

## 5. Миграции

```bash
# статус миграций
./gradlew run --args="db status config.yml"

# dry run: SQL печатается, но не применяется
./gradlew run --args="db migrate config.yml --dry-run"

# применение
./gradlew run --args="db migrate config.yml"
```

То же через собранный дистрибутив:

```bash
./build/install/task-service/bin/task-service db status  config.yml
./build/install/task-service/bin/task-service db migrate config.yml --dry-run
./build/install/task-service/bin/task-service db migrate config.yml
```

## 6. Запуск приложения

```bash
./gradlew run --args="server config.yml"
# либо
./build/install/task-service/bin/task-service server config.yml
```

* application port: **http://localhost:8080**
* admin port: **http://localhost:8081** (`/healthcheck`, `/metrics`, `/tasks`)

Проверка health check:

```bash
curl -s http://localhost:8081/healthcheck | jq
```

### Через Docker Compose

```bash
cp .env.example .env
docker compose up --build
```

Порядок: `postgres` (ждет healthcheck) → `migrations` (одноразовый сервис,
`db migrate`) → `app` (стартует по `depends_on: service_completed_successfully`).

### Health checks

`GET http://localhost:8081/healthcheck` возвращает:

* `postgresql` — явная проверка из `PostgresHealthCheck` (`SELECT 1` через
  `Jdbi.withHandle`, соединение возвращается в пул);
* `jdbi` — проверка, которую `JdbiFactory` регистрирует автоматически по имени,
  переданному при создании `Jdbi`; она выполняет `validationQuery` из
  `config.yml`;
* `deadlocks` — стандартная проверка Dropwizard.

Имя, передаваемое в `JdbiFactory.build(...)`, обязано отличаться от имени
явного health check: при совпадении приложение падает на старте с
`IllegalArgumentException: A health check named ... already exists`.

## 7. Примеры curl

```bash
# регистрация
curl -i -X POST http://localhost:8080/api/users/register \
  -H 'Content-Type: application/json' \
  -d '{"login":"alice","password":"alice-password"}'

# логин -> токен
TOKEN=$(curl -s -X POST http://localhost:8080/api/users/login \
  -H 'Content-Type: application/json' \
  -d '{"login":"alice","password":"alice-password"}' | jq -r .token)

# создание задания (202 + Location)
curl -i -X POST http://localhost:8080/api/jobs \
  -H "Authorization: Bearer $TOKEN"

# список своих заданий
curl -s http://localhost:8080/api/jobs \
  -H "Authorization: Bearer $TOKEN" | jq

# конкретное задание
curl -s http://localhost:8080/api/jobs/<jobId> \
  -H "Authorization: Bearer $TOKEN" | jq
```

Формат ошибки одинаков для всех эндпоинтов:

```json
{ "code": "INVALID_CREDENTIALS", "message": "Invalid login or password" }
```

| Ситуация | HTTP | code |
|---|---|---|
| ошибка валидации | 400 | `VALIDATION_ERROR` |
| неверные учетные данные | 401 | `INVALID_CREDENTIALS` |
| отсутствующий/неверный токен | 401 | `INVALID_TOKEN` |
| отсутствующее или чужое задание | 404 | `JOB_NOT_FOUND` |
| повторная регистрация login | 409 | `LOGIN_ALREADY_EXISTS` |
| переполнение пула исполнителей | 503 | `EXECUTOR_CAPACITY_EXCEEDED` |
| внутренняя ошибка | 500 | `INTERNAL_ERROR` |

## 8. WebSocket

```bash
# websocat
websocat "ws://localhost:8080/ws/jobs?token=$TOKEN"

# wscat
wscat -c "ws://localhost:8080/ws/jobs?token=$TOKEN"
```

События приходят на каждый шаг прогресса:

```json1
{"jobId":"...","status":"RUNNING","progress":45,"updatedAt":"2026-01-01T10:00:00Z"}
```
```json2
{"jobId":"...","status":"FAILED","progress":45,"updatedAt":"...","errorMessage":"..."}
```

### Поведение при недействительном токене

Реализован **предпочтительный вариант: upgrade отклоняется с HTTP 401**.
`JobWebSocketCreator` проверяет токен до создания endpoint'а; при неудаче он
возвращает `null` и отправляет `401` через `JettyServerUpgradeResponse.sendError(...)`.
WebSocket-сессия при этом не создается и в реестре не регистрируется —
`onWebSocketOpen` не вызывается вообще.

## 9. Проверка двух пользователей и двух WebSocket-соединений

```bash
# 1. два пользователя
curl -s -X POST http://localhost:8080/api/users/register -H 'Content-Type: application/json' \
  -d '{"login":"alice","password":"alice-password"}'
curl -s -X POST http://localhost:8080/api/users/register -H 'Content-Type: application/json' \
  -d '{"login":"bob","password":"bob-password"}'

# 2. два токена
A=$(curl -s -X POST http://localhost:8080/api/users/login -H 'Content-Type: application/json' \
  -d '{"login":"alice","password":"alice-password"}' | jq -r .token)
B=$(curl -s -X POST http://localhost:8080/api/users/login -H 'Content-Type: application/json' \
  -d '{"login":"bob","password":"bob-password"}' | jq -r .token)

# 3. в двух отдельных терминалах
websocat "ws://localhost:8080/ws/jobs?token=$A"
websocat "ws://localhost:8080/ws/jobs?token=$B"

# 4. в третьем терминале — запуск заданий обоими пользователями
curl -s -X POST http://localhost:8080/api/jobs -H "Authorization: Bearer $A"
curl -s -X POST http://localhost:8080/api/jobs -H "Authorization: Bearer $B"
```

Ожидаемо: каждый терминал видит события **только своих** заданий.
Дополнительно можно открыть второе соединение с тем же `$A` — оба соединения
Alice получат одинаковый поток событий (несколько сессий на пользователя
поддерживаются).

Проверка изоляции по REST:

```bash
JOB_B=$(curl -s -X POST http://localhost:8080/api/jobs -H "Authorization: Bearer $B" | jq -r .jobId)
curl -i -s http://localhost:8080/api/jobs/$JOB_B -H "Authorization: Bearer $A"   # 404
```

Проверка переполнения пула (при `poolSize=1`, `queueCapacity=1`):

```bash
for i in $(seq 1 10); do
  curl -s -o /dev/null -w "%{http_code}\n" -X POST http://localhost:8080/api/jobs \
    -H "Authorization: Bearer $A"
done
# часть ответов — 503 EXECUTOR_CAPACITY_EXCEEDED, такие задания сразу FAILED
```

## 10. Известные ограничения

1. **Токены в `user_sessions` не имеют срока действия (TTL) и не отзываются.**
   Это осознанное упрощение: нет ни `expires_at`, ни фонового удаления
   просроченных сессий, ни эндпоинта logout. Токен действителен, пока строка
   существует в таблице.
2. **WebSocket-токен передается query-параметром** — демонстрационное упрощение.
   Полный query string не логируется, токен не выводится в логи, но в production
   предпочтителен одноразовый WebSocket ticket или cookie-based аутентификация.
3. **Прогресс задания имитируется** (20 шагов по 1 секунде), реальной полезной
   нагрузки нет.
4. **После рестарта выполнение не возобновляется.** Задания в PENDING и RUNNING
   переводятся в FAILED с причиной `Service restarted before job completion`.
5. **PENDING → FAILED не входит в нормальный жизненный цикл**, но необходим как
   аварийный переход в двух случаях (отклонение пулом, рестарт сервиса).
   В `JobStatusTransition` он вынесен в отдельную таблицу abort-переходов.
6. **Отсутствует пагинация** в `GET /api/jobs`: возвращается весь список
   заданий пользователя.
7. **Нет rate limiting** на регистрацию и логин.
8. **Тесты требуют доступный Docker** (Testcontainers). Локальный PostgreSQL
   при этом не нужен.
9. **Задание, прерванное при остановке сервиса**, помечается FAILED с причиной
   `Service is shutting down before job completion`, если успевает обработать
   прерывание; иначе его подберет восстановление при следующем старте.
10. **Приложение нельзя одновременно запускать в IDE и в контейнере** без
    смены портов: `APP_HOST_PORT`/`ADMIN_HOST_PORT` в `.env` и
    `APP_PORT`/`ADMIN_PORT` для локального процесса.
11. **HTTPS не настроен** — сервис слушает открытый HTTP; терминация TLS
    предполагается на уровне reverse proxy.
