# Book Lending System

A RESTful book lending system built with Spring Boot.

## Architecture

The project follows a layered architecture:

```
src/main/java/se/lexicon/springboot_practice/
├── controller/       # HTTP request handling (REST endpoints)
│   ├── BookController
│   ├── BorrowController
│   ├── MemberController
│   └── HomeController
├── service/          # Business logic
│   ├── BookService
│   ├── MemberService
│   └── BorrowService
├── repository/       # Data access layer (Spring Data JPA)
│   ├── BookRepository
│   ├── MemberRepository
│   └── BorrowRecordRepository
├── entity/           # JPA entities (database models)
│   ├── Book
│   ├── Member
│   └── BorrowRecord
├── dto/              # Data Transfer Objects
│   ├── BorrowRequest
│   └── BorrowResponse
├── exception/        # Global error handling
│   ├── GlobalExceptionHandler
│   ├── BookNotAvailableException
│   └── ResourceNotFoundException
└── DataSeeder        # Idempotent demo data, dev profile only
```

**Request flow:** `Controller → Service → Repository → Database`

## Technologies

| Technology | Purpose |
|---|---|
| Spring Boot 4.2 | Application framework |
| Spring Web MVC | REST API |
| Spring Data JPA | Data access abstraction |
| Spring Security | Authentication & authorization |
| Spring Validation | Request validation |
| Hibernate | ORM / schema validation |
| Flyway | Versioned H2 and MySQL migrations |
| H2 (in-memory) | Local development database |
| MySQL | Production database |
| Lombok | Boilerplate reduction |
| Spring DevTools | Live reload during development |
| Maven Wrapper | Build tool |
| Java 21 | Language version |

## Running locally

Select the development profile explicitly:

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

The app runs at http://localhost:8082 with a disposable in-memory H2 database.
Only the `dev` profile seeds sample books and members. Repeating the seeder skips
existing ISBNs and emails and preserves existing book availability. The H2 console
is disabled. Supply `SPRING_SECURITY_USER_PASSWORD` to set the librarian password.

## Database configuration

Flyway applies versioned migrations from `db/migration/{vendor}` for H2 and MySQL.
Hibernate uses `ddl-auto=validate` and never creates or drops tables. Open Session
in View is disabled; DTO mapping and relationship fetching happen in service
transactions.

| Profile | Database | Demo data |
|---|---|---|
| `dev` | Disposable in-memory H2 | Seeded idempotently |
| `test` | Isolated in-memory H2 by default | Created by individual tests |
| `prod` | External MySQL configured by environment | Never seeded |

Production requires `DB_URL` (a MySQL JDBC URL), `DB_USERNAME`, `DB_PASSWORD`,
`SPRING_PROFILES_ACTIVE=prod`, and `SPRING_SECURITY_USER_PASSWORD`. With no
explicit development/test profile, database credentials must also be supplied;
there is no implicit in-memory database fallback. Keep credentials outside source
control. The production database/user must already exist and the migration user
needs permission to create the schema objects.

The initial migrations target **new, empty databases**. For an existing schema,
back up the database, reconcile its schema and data with the migration, and plan
an explicit Flyway baseline before rollout. Automatic baselining and Flyway clean
are disabled.

Run `mvn test` to test H2 migrations, lending races, history retention, validation,
pagination, query counts, development seeding, and security. CI also runs the same
suite against MySQL. To use an isolated MySQL test database locally:

```bash
mvn test -Dspring.datasource.url='jdbc:mysql://localhost:3306/library_tests' \
  -Dspring.datasource.username=library_test -Dspring.datasource.password='<test-password>'
```

The regression tests delete fixture rows, so use a dedicated test database.

## Lending and pagination

Borrow requests require positive `bookId` and `memberId` values and `borrowDays`
between **1 and 365**, inclusive. Invalid requests return HTTP 400. Borrowing and
returning lock the book before modifying loan state; a competing loan or duplicate
return returns HTTP 409. Book/member deletion also locks the entity and returns
409 whenever any loan history references it, including returned loans.

The book, available-book, member, member-history, and overdue list endpoints now
return a page envelope instead of a bare array:

```json
{"content": [], "page": 0, "size": 20, "totalElements": 0, "totalPages": 0}
```

Use `?page=0&size=20&sort=id,asc`. Pages are zero-based, default to 20 items, and are
capped at 100. Consumers must read `content` and request subsequent pages. History
and overdue queries fetch the book/member associations together rather than
issuing one query per related entity.

## Book search with JPA Specifications

`GET /api/books` accepts optional `title`, `author`, and `available` filters:

```text
/api/books?title=spring&author=wall&available=true&page=0&size=10&sort=title,asc
```

Title and author use case-insensitive substring matching, trim surrounding spaces,
and ignore blank values. `%`, `_`, and `!` match literally. Filters combine with
AND; omit `available` to include both available and borrowed books. No filters
returns the existing paginated catalog. The `/api/books/available` endpoint also
remains available.

For learning, follow `BookController` → `BookService.searchBooks` →
`BookSpecifications.matching` → `BookRepository.findAll(specification, pageable)`.
The repository extends `JpaSpecificationExecutor<Book>`. Each Specification builds
a Criteria API predicate; `.and(...)` combines them into a database query before
pagination and sorting. DTO mapping stays inside the service transaction.
Substring matching is useful for this small catalog; a larger catalog may need
a dedicated search index rather than leading-wildcard LIKE queries.

## HTTP errors

Malformed or missing JSON bodies and invalid path parameter types return HTTP 400.
Unsupported methods return 405 with an `Allow` header; unsupported request media
and response formats return 415 and 406 respectively. Spring MVC supplies standard
problem details for these protocol errors. Bean validation retains the existing
field-to-message response, and domain errors retain the `error` response field.
Unexpected failures return a generic 500 response and are logged on the server.

## Optional AI integration

The application provides an opt-in Spring AI integration with pluggable model
providers. AI is **disabled by default**; normal startup and CI tests do not
require a model server, credentials, or downloaded models. This feature prepares
client beans for future consumers and does not expose an AI endpoint.

No provider implementation is bundled. To enable AI, add an `AiModelProvider`
adapter and explicitly supply its provider ID, server URL, and model ID. There is
no default provider, endpoint, or model. Provision the model separately when required by
its provider.

```bash
AI_ENABLED=true \
AI_PROVIDER='<registered-provider-id>' \
AI_BASE_URL='https://your-model-server.example' \
AI_MODEL='<provider-model-id>' \
./mvnw spring-boot:run
```

Replace the placeholders with settings supported by your installed adapter.
Selecting a provider ID does not install an integration. Configure any provider
credentials through that adapter's external configuration.

| Environment variable | Default | Purpose |
|---|---|---|
| `AI_ENABLED` | `false` | Create the AI model and client beans |
| `AI_PROVIDER` | Required when enabled | ID of a registered `AiModelProvider` bean |
| `AI_BASE_URL` | Required when enabled | Provider's HTTP(S) server URL |
| `AI_MODEL` | Required when enabled | Provider model ID |
| `LIBRARY_AI_CONNECT_TIMEOUT_SECONDS` | `5` | Connection timeout, 1–30 seconds |
| `LIBRARY_AI_READ_TIMEOUT_SECONDS` | `60` | Synchronous response timeout, 1–300 seconds |
| `LIBRARY_AI_MAX_OUTPUT_TOKENS` | `512` | Maximum generated tokens, 1–4096 |
| `LIBRARY_AI_TEMPERATURE` | `0.2` | Generation temperature, 0–2 |

Settings bind to `library.ai` configuration properties and are validated when AI
is enabled. Missing or invalid settings, unknown providers, and duplicate selected
provider IDs fail startup. Provider-specific environment variable fallbacks are
not used. The integration creates a `ChatModel` named `aiChatModel` and a
`ChatClient` named `aiChatClient` only when enabled. Consumers depend on these
Spring AI interfaces rather than a provider implementation or a particular use
case.

### Adding a provider

Implement `AiModelProvider` and register it as a Spring bean using `@Component`
or `@Bean`. Its `id()` is selected through `AI_PROVIDER`; its
`createChatModel(...)` constructs the provider-specific Spring AI model using
the common settings and managed HTTP client. Shared configuration and consuming
services require no changes or provider switches. Add the provider's dependencies,
credential configuration, and tests in that adapter.

Adapters must honor the configured timeout and generation limits, avoid startup
network calls and model downloads, and configure retries explicitly. The supplied
HTTP client is managed by Spring and closes at shutdown; adapters must not close
it. Provider credentials belong in external configuration, never in the common
model settings or source control. Provider adapters own transport behavior,
including retries and timeout enforcement. Streaming needs separate transport and
timeout configuration.

The configured server receives prompts and may incur usage costs or consume local
resources. Use a trusted endpoint supplied by the operator. Apply authentication,
authorization, and request limits when adding an AI endpoint.

Run `mvn test` to verify disabled startup, required configuration, property
validation, configured request options, custom provider selection, ambiguous
provider rejection, client delegation, and error propagation. Tests register
mock providers and models; they do not call a model server. Each adapter should
add its own transport, timeout, and retry tests.
