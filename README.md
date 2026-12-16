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
