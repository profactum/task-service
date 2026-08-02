# Задача

Сгенерируй полностью рабочий backend-проект сервиса фоновых заданий.

Проект должен компилироваться на Java 21, запускаться локально через Gradle
и полностью запускаться через Docker Compose вместе с PostgreSQL.

## Основные параметры

- Project name: `task-service`
- Base package: `one.vpl.taskservice`
- Java: 21
- Build system: Gradle, Groovy DSL
- Web framework: Dropwizard 5.0.1
- Использовать Jakarta API (`jakarta.*`), совместимое с Dropwizard 5
- Spring и любые Spring-зависимости запрещены
- Lombok не использовать
- Hibernate, JPA и другие ORM не использовать
- Все модули Dropwizard должны использовать одну и ту же точную версию,
  вынесенную в переменную `dropwizardVersion` в build.gradle.
  Перед генерацией кода укажи выбранную версию и не смешивай разные версии модулей.

## Исходное состояние проекта

Проект уже существует как пустой Gradle-проект.

Существующие параметры:

- `rootProject.name = 'task-service'`;
- Gradle Groovy DSL;
- group: `one.vpl`;
- Java toolchain: 21;
- Gradle Wrapper уже создан;
- исходного Java-кода пока нет.

Не создавать вложенный проект и не менять Gradle DSL.
Все файлы необходимо создавать относительно корня существующего проекта.

Gradle Wrapper уже создан и проверен.
Не изменять файлы:

- `gradlew`;
- `gradlew.bat`;
- `gradle/wrapper/gradle-wrapper.jar`;
- `gradle/wrapper/gradle-wrapper.properties`.

Не менять версию Gradle.
Изменять только `build.gradle` и файлы исходного проекта.

## База данных

Использовать:

- PostgreSQL;
- Dropwizard `DataSourceFactory`;
- Dropwizard JDBI3;
- JDBI SQL Object API;
- Dropwizard Migrations с Liquibase.

Не создавать JDBC-соединения вручную и не подключать отдельный пул соединений
поверх управляемого Dropwizard DataSource.

UUID должен генерироваться приложением,
а не PostgreSQL.

Миграции должны создавать таблицы:

### users

- id UUID primary key;
- login varchar unique not null;
- password_hash varchar not null;
- created_at timestamptz not null.

### user_sessions

- token varchar primary key;
- user_id UUID not null references users(id);
- created_at timestamptz not null.

### jobs

- id UUID primary key;
- user_id UUID not null references users(id);
- status varchar not null;
- progress integer not null;
- error_message varchar nullable;
- created_at timestamptz not null;
- updated_at timestamptz not null.

Статусы задания:

- PENDING;
- RUNNING;
- COMPLETED;
- FAILED.

Допустимые переходы:

- PENDING → RUNNING;
- RUNNING → COMPLETED;
- RUNNING → FAILED.

PostgreSQL должен быть источником истины для состояния задания.

Обновление статуса задания в БД должно быть условным относительно текущего
статуса (например, `WHERE id = :id
  AND user_id = :userId
  AND status = :expectedStatus`),
чтобы переход состояния гарантировался на уровне БД, а не только в Java-коде.

DAO-методы, выполняемые в пользовательском контексте, должны учитывать
`user_id` непосредственно в SQL, а не сначала загружать объект и затем проверять
владельца только в Java.

При старте приложения задания в статусах PENDING и RUNNING должны переводиться
в FAILED с причиной `Service restarted before job completion`.
Автоматическое восстановление выполнения после рестарта не реализовывать.

## Пользователи и аутентификация

Реализовать:

- `POST /api/users/register`;
- `POST /api/users/login`.

Пароли хэшировать BCrypt.
Использовать библиотеку `at.favre.lib:bcrypt` (или `org.mindrot:jbcrypt`) — без Spring Security и без сторонних DI-фреймворков.
Не использовать SHA-256 или другое быстрое хэширование паролей.
Пароли и токены не должны попадать в логи.

После успешного логина сервер создает криптографически случайный opaque token,
сохраняет его в `user_sessions` и возвращает клиенту.

REST-запросы аутентифицируются через:

`Authorization: Bearer <token>`

JWT не использовать.

## Фоновые задания

Реализовать:

- `POST /api/jobs`;
- `GET /api/jobs`;
- `GET /api/jobs/{jobId}`.

`POST /api/jobs` должен:

1. создать запись со статусом PENDING;
2. передать задание в управляемый пул исполнителей;
3. немедленно вернуть `202 Accepted`;
4. вернуть идентификатор задания и заголовок `Location`.

Не использовать `@Suspended AsyncResponse` без необходимости.
HTTP-поток не должен ожидать завершения фонового задания.

Выполнение задания имитируется в течение приблизительно 20 секунд:
прогресс изменяется от 0 до 100 и сохраняется в PostgreSQL.

Использовать `ThreadPoolExecutor` с:

- фиксированным количеством worker-потоков;
- ограниченной очередью `ArrayBlockingQueue`;
- политикой отказа `AbortPolicy`.

Параметры должны задаваться через `src/main/resources/config.yml`:

- `jobExecutor.poolSize`;
- `jobExecutor.queueCapacity`;
- `jobExecutor.shutdownTimeoutSeconds`.

При отклонении задания после создания записи оно должно быть условно
переведено из PENDING в FAILED с причиной `Executor capacity exceeded`
и не должно оставаться в PENDING.

Не использовать:

- `ForkJoinPool.commonPool()`;
- `CompletableFuture.runAsync()` без явно переданного executor;
- создание отдельного неуправляемого потока на каждый HTTP-запрос.

При остановке приложения пул должен корректно прекращать прием новых задач
и завершаться с ограниченным timeout.

Если пул исполнителей и его очередь заполнены, `POST /api/jobs` должен
вернуть `503 Service Unavailable` с понятным JSON-телом ответа.
Необработанный `RejectedExecutionException` не должен доходить до клиента
и не должен приводить к падению HTTP-обработчика.

Несколько пользователей должны иметь возможность одновременно запускать задания.

Пользователь может читать и получать события только своих заданий.
При запросе чужого задания возвращать 404, чтобы не раскрывать его существование.

Не использовать reflection.
Не использовать ServiceLoader.
Не использовать runtime classpath scanning.
Все зависимости должны создаваться вручную в Application.run().

Не логировать:
- пароли
- токены
- Authorization header
- query parameter token
- StackTrace уровня INFO/WARN

Все исключения логировать один раз.

Не дублировать логирование в Resource и Service одновременно.

## WebSocket

Использовать Jetty WebSocket API, совместимый с версией Jetty,
которую использует Dropwizard 5 (Jetty 12).
Учти, что WebSocket API в Jetty 12 значительно отличается от API в Jetty 9–11
и от `javax.websocket`/JSR-356 — используй именно актуальный для Jetty 12
native API, а не устаревшие подходы.

WebSocket endpoint:

`/ws/jobs?token=<opaque-token>`

Недействительный токен не должен приводить к регистрации WebSocket-сессии.
Предпочтительно отклонить upgrade с HTTP 401. Если используемый Jetty 12 API
не позволяет удобно вернуть такой ответ в выбранной интеграции, соединение
необходимо немедленно закрыть с подходящим WebSocket policy close code.
Выбранное поведение описать в README.

Один пользователь может иметь несколько одновременных WebSocket-сессий.

Реестр сессий должен быть потокобезопасным и хранить набор сессий для каждого
`user_id`, например через `ConcurrentHashMap` и потокобезопасный набор
или эквивалентное решение.

Событие прогресса должно содержать:

- jobId;
- status;
- progress;
- updatedAt;
- errorMessage, если задание завершилось ошибкой.

События должны отправляться только сессиям владельца задания.

При закрытии соединения или ошибке сессия должна удаляться из реестра.
Ошибка отправки в одну WebSocket-сессию не должна останавливать задачу
и не должна мешать отправке другим сессиям пользователя.

Передача WebSocket-токена в query parameter является демонстрационным
упрощением. Не логировать полный query string и не выводить токен в application
logs. В production предпочтителен одноразовый WebSocket ticket или безопасная
cookie-based аутентификация.

## Конкурентность

Resource-классы должны оставаться stateless.

Не хранить изменяемое состояние задания внутри REST-resource.

Прокомментировать только действительно важные места:

- управление пулом исполнителей;
- безопасную маршрутизацию WebSocket-сессий;
- переходы статусов;
- обработку остановки сервиса.

Не добавлять комментарии, которые просто пересказывают очевидный код.

## Структура проекта

Использовать пакеты:

- `one.vpl.taskservice`;
- `one.vpl.taskservice.api`;
- `one.vpl.taskservice.auth`;
- `one.vpl.taskservice.core`;
- `one.vpl.taskservice.db`;
- `one.vpl.taskservice.resources`;
- `one.vpl.taskservice.services`;
- `one.vpl.taskservice.websocket`;
- `one.vpl.taskservice.health`.

Использовать стандартную структуру Dropwizard:

- класс Application;
- класс Configuration;
- `initialize(Bootstrap<...>)`;
- `run(Configuration, Environment)`;
- `src/main/resources/config.yml`.

Использовать constructor injection вручную, без DI-фреймворка.
Не использовать глобальные mutable singleton-объекты.

## Обработка ошибок

Использовать единый JSON-формат ошибки для всех эндпоинтов, например:

```json
{ "code": "INVALID_CREDENTIALS", "message": "..." }
```

Добавить понятные JSON-ответы (в едином формате выше) с явными HTTP-статусами:

- ошибка валидации — `400`;
- неверные учетные данные — `401`;
- отсутствующий или неверный токен — `401`;
- отсутствующее или чужое задание — `404`;
- конфликт при регистрации существующего login — `409`;
- переполнение пула исполнителей — `503`;
- внутренние ошибки — `500`.

Не возвращать stack trace клиенту.
Ошибки должны логироваться через SLF4J, без `printStackTrace()`.

## Health checks и operational endpoints

Добавить Dropwizard health check подключения к PostgreSQL.

Сохранить стандартный admin connector Dropwizard.
В README указать адреса application port и admin port.

Health check должен использовать управляемый DataSource/JDBI и выполнять
легкий запрос вида `SELECT 1`, не открывая соединение, которое остается
незакрытым.

## Миграции

Подключить Dropwizard Migrations.

README должен содержать команды:

- проверка статуса миграций;
- dry run;
- применение миграций через `db migrate`.

Docker Compose должен содержать отдельный одноразовый сервис миграций,
который применяет миграции до запуска основного приложения.
Сервис приложения должен ждать успешного завершения сервиса миграций через
`depends_on` с условием `service_completed_successfully` (Docker Compose v2),
а не просто через health check PostgreSQL.

## Docker

Добавить:

- multi-stage `Dockerfile`;
- `docker-compose.yml`;
- PostgreSQL;
- migration service;
- application service;
- health checks;
- volume для PostgreSQL.

Не помещать пароли непосредственно в Dockerfile.
Допускаются демонстрационные значения через `.env.example`.

После выполнения:

`docker compose up --build`

должны примениться миграции и запуститься работоспособное приложение.

## Тесты

Минимальный набор тестов:

1. DAO integration test (Testcontainers)
    - пользователь получает только свои задания
    - чужое задание не находится
    - обновление чужого задания невозможно

2. Service unit test
    - service возвращает 404,
      если DAO не нашел задание пользователя

3. Job status transition unit test

4. WebSocket registry unit test

Использовать JUnit Jupiter.
Не требовать установленного локально PostgreSQL для тестов.

## README

README должен содержать:

1. описание архитектуры;
2. требования для запуска;
3. локальный запуск PostgreSQL;
4. команды сборки;
5. команды миграций;
6. запуск приложения;
7. примеры `curl` для регистрации, логина, создания и чтения задания;
8. пример подключения через `wscat` или `websocat`;
9. инструкцию проверки двух пользователей с двумя WebSocket-соединениями;
10. известные ограничения решения (в том числе явно указать, что токены
    в `user_sessions` не имеют срока действия/TTL — это осознанное упрощение).

## Формат результата

Сначала покажи дерево проекта.

Затем создай полный проект без заглушек и пропусков.

Не используй:

- псевдокод;
- `TODO` вместо реализации;
- фразы «остальной код аналогичен»;
- пропущенные импорты;
- сокращенные версии файлов.

Если весь проект не помещается в одно сообщение — продолжай в следующих
сообщениях без сокращений, начиная с оставшихся файлов, не повторяя уже
переданные.

Все зависимости должны иметь совместимые версии.
Проект должен успешно выполнять:

`./gradlew clean test`

и запускаться локально после применения миграций.

## Порядок работы

Не генерируй ни одного Java-файла
до моего подтверждения.

Первый ответ должен содержать ТОЛЬКО

- анализ требований;
- список зависимостей;
- дерево проекта;
- потенциальные проблемы;
- порядок генерации.

Сначала:

1. проверь требования на противоречия;
2. выбери и перечисли точные версии зависимостей;
3. проверь совместимость Dropwizard 5, Jetty 12, JDBI3, Liquibase,
   JUnit и Testcontainers;
4. покажи полное дерево проекта;
5. разбей генерацию на логические группы файлов.

После этого остановись и дождись подтверждения.