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
└── DataSeeder        # Seeds initial data on startup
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
| Hibernate | ORM / DDL generation |
| H2 (in-memory) | Local development database |
| MySQL | Production database |
| Lombok | Boilerplate reduction |
| Spring DevTools | Live reload during development |
| Maven Wrapper | Build tool |
| Java 21 | Language version |

## Running Locally

```bash
./mvnw spring-boot:run
```

- App: http://localhost:8082
- H2 Console: http://localhost:8082/h2-console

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

## Book search with JPA Specifications

`GET /api/books` accepts optional `title`, `author`, and `available` filters:

```text
/api/books?title=spring&author=wall&available=true&page=0&size=10&sort=title,asc
```

Title and author use case-insensitive substring matching, trim surrounding spaces,
and ignore blank values. `%`, `_`, and `!` match literally. Filters combine with
AND; omit `available` to include both available and borrowed books. No filters
returns the full catalog as a page. The `/api/books/available` endpoint retains its existing array response.

For learning, follow `BookController` → `BookService.searchBooks` →
`BookSpecifications.matching` → `BookRepository.findAll(specification, pageable)`.
The repository extends `JpaSpecificationExecutor<Book>`. Each Specification builds
a Criteria API predicate; `.and(...)` combines them into a database query before
pagination and sorting. DTO mapping stays inside the service transaction.
Substring matching is useful for this small catalog; a larger catalog may need
a dedicated search index rather than leading-wildcard LIKE queries.


The book search response is a page envelope (`content`, `page`, `size`,
`totalElements`, `totalPages`), replacing the catalog endpoint’s bare array.
Pages default to 18 items and are capped at 100.

## Loan relationships and fetching

`Book.borrowRecords` and `Member.borrowRecords` provide lazy loan-history
collections. Their `mappedBy` values refer to `BorrowRecord.book` and
`BorrowRecord.member`, which own the foreign keys. Set these owning references
when saving a loan; when keeping entities in memory, update both sides of the
relationship. No cascading operations or orphan removal are configured, so
removing a collection entry does not delete loan history.

Both loan references use `FetchType.LAZY`. Member-history and overdue queries
use `@EntityGraph(attributePaths = {"book", "member"})` to fetch the details
needed by response DTOs without a separate query for every loan. Other lazy
associations should be accessed inside a transaction. Generated `toString` and
equality methods exclude loan associations to avoid recursive traversal.

`RepositoryTests` verifies lazy loading, inverse history navigation, and fetched
details remaining readable after the persistence context is cleared.

## Concurrent borrowing

`Book.version` uses JPA `@Version` optimistic locking. When two transactions read
the same available book, only one can commit its availability update. The other
transaction rolls back, including its loan record, and the API returns HTTP 409.
Reload the book before deciding whether to retry; an already borrowed book remains
unavailable. The version is managed by JPA and is not accepted in request DTOs.

`ConcurrentBorrowingTests` synchronizes two independent transactions after they
read the same version, then checks one successful commit, one optimistic conflict,
one new loan, and an unavailable book with an incremented version.

## Testing

Run `mvn clean verify` for tests and JaCoCo coverage. See the
[testing roadmap](docs/testing-roadmap.md) for coverage by layer, fixture isolation,
and planned database-container testing.
