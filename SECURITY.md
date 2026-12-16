# Security baseline

The API uses Spring Security HTTP Basic authentication. Set
`SPRING_SECURITY_USER_PASSWORD` to a strong secret outside source control and
optionally set `LIBRARY_STAFF_USERNAME` (default: `librarian`). Without a supplied
password, Spring Boot generates a temporary development password at startup.
Spring Boot binds `SPRING_SECURITY_USER_PASSWORD` directly to
`spring.security.user.password` through relaxed environment binding; no placeholder
in `application.properties` is required. `LIBRARY_STAFF_PASSWORD` is not used.
Use HTTPS for deployed traffic; Basic credentials must never travel over public
HTTP. Set `SERVER_SERVLET_SESSION_COOKIE_SECURE=true` when deploying behind HTTPS.

Only `GET /` is public. Authenticated users can read the book catalog.
This is intentional: the GET catalog rule precedes the librarian rule, which
protects the remaining catalog methods. Catalog reads do not require a librarian role.
The `LIBRARIAN` role is required for catalog changes, all member information, and
all lending operations. Unlisted routes are denied. The bootstrap account has
the librarian role. Members are library records, not authenticated accounts;
member self-service requires an explicit identity-to-member ownership model.

CSRF protection remains enabled because browsers can automatically send Basic
credentials. Before POST, PUT, or DELETE, authenticate a `GET /api/csrf`, retain
the session cookie, and send the returned token using the returned header name
(normally `X-CSRF-TOKEN`) together with that cookie and authentication credentials.
Do not cache or log tokens. Cross-origin access is not enabled.

The H2 console and SQL logging are disabled. The current H2 in-memory database,
`create-drop` schema strategy, and sample data seeder remain development choices.
Before production, configure durable storage, migrations, individual staff
identities through a managed identity provider, and gateway rate limiting.

Run `mvn test` to verify authentication, role boundaries, CSRF, blocked routes,
and security response headers.
