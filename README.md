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

## Optional local AI setup

The first AI feature configures a Spring AI client for local Ollama inference.
It is **disabled by default**. The application and CI tests do not need Ollama,
an API key, or a downloaded model. Recommendation endpoints will be added in a
separate feature; this step only prepares the client.

Install [Ollama](https://ollama.com/download), start it with `ollama serve` if it
is not already running, and download the default model explicitly:

```bash
ollama pull mistral:7b
```

Run the application with AI enabled:

```bash
AI_ENABLED=true OLLAMA_MODEL=mistral:7b ./mvnw spring-boot:run
```

| Environment variable | Default | Purpose |
|---|---|---|
| `AI_ENABLED` | `false` | Create the AI model and client beans |
| `AI_PROVIDER` | `ollama` | Provider; only Ollama is implemented in this feature |
| `OLLAMA_BASE_URL` | `http://localhost:11434` | Server URL configured by the operator |
| `OLLAMA_MODEL` | `mistral:7b` | Installed model tag |
| `LIBRARY_AI_CONNECT_TIMEOUT_SECONDS` | `5` | Connection timeout, 1–30 seconds |
| `LIBRARY_AI_READ_TIMEOUT_SECONDS` | `60` | Synchronous response timeout, 1–300 seconds |
| `LIBRARY_AI_MAX_OUTPUT_TOKENS` | `512` | Maximum generated tokens, 1–4096 |
| `LIBRARY_AI_TEMPERATURE` | `0.2` | Generation temperature, 0–2 |

Settings bind to the validated `library.ai` configuration properties. Invalid
settings fail startup. Configuration creates a provider-neutral `ChatModel` bean
named `recommendationChatModel` and a `ChatClient` named `recommendationChatClient`
only when enabled. Inject them with qualifiers if other models are added later.

Startup never contacts Ollama or downloads a model. Synchronous calls use the
configured timeouts and make one attempt, without automatic retries. Streaming
is outside this feature; its reactive transport needs separate timeout settings.
Client resources close when the application shuts down.

Local inference has no paid API usage, but uses your machine's memory and compute.
Changing the server URL changes where prompts are sent. Keep the Ollama server
on a trusted network; the URL must not come from user input. This branch does not
include the earlier security work: bring in authentication and request limits
before exposing a future AI endpoint publicly.

Run `mvn test` to verify disabled startup, property validation, configured request
options, provider failure handling, and response timeouts. Tests use an HTTP stub
on loopback and never call a real model.
