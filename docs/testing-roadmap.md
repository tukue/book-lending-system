# Testing roadmap

Run `mvn clean verify` locally. CI runs the same command on pushes and pull
requests, then uploads Surefire results and the JaCoCo HTML/XML report. Open
`target/site/jacoco/index.html` for coverage. Coverage is diagnostic; no arbitrary
percentage threshold is enforced yet. Both Mockito and JaCoCo attach as explicit
agents so Mockito does not depend on dynamic agent attachment on Java 25.

| Area | Status | Coverage implemented | Future follow-up (not implemented) |
| --- | --- | --- | --- |
| Concurrency | Implemented | Two different members read the same available book version; one commits, one conflicts, one active loan remains | Repeat against the selected production database |
| Rollback | Implemented | Loan save fails after a real availability UPDATE is flushed; availability, version, and loan count roll back | Exercise additional database constraint failures |
| Services | Implemented | Borrow success, unavailable/missing book, missing member, return twice; active loans prevent book/member deletion | Additional update and deletion edge cases |
| Repositories | Implemented | `@DataJpaTest` checks combined search filters, counts, sorting, pagination, member history, persisted relationships, overdue exclusions | Query-count checks if lazy-loading performance becomes a concern |
| REST/security | Implemented | Borrow validation, optimistic/unavailable conflicts as HTTP 409, unauthenticated/ordinary-user deletion denial; existing authentication and CSRF tests | Real-server concurrency test if async request handling is introduced |
| CI/coverage | Implemented | Maven verify, explicit Mockito agent, JaCoCo report, uploaded artifacts | Agree on meaningful coverage checks after inspecting the baseline |

Borrow requests now require positive book/member IDs and a borrowing duration of
1–365 days, inclusive. Invalid requests return HTTP 400 before reaching the service.

Repository tests roll back their fixtures. Concurrency and rollback tests use
separate in-memory H2 databases and close their application contexts afterward.
Search API tests commit fixtures and delete only their own rows. Mockito service
tests verify business decisions; they do not prove transaction rollback. The
rollback integration test uses a real transaction and a spy only to inject the
loan-save failure after flushing the book update.

The repository currently includes H2 and MySQL drivers, not PostgreSQL. Introduce
Testcontainers alongside a deliberate database choice: add the chosen driver,
container dependency, connection wiring, and CI support together. Do not treat
H2 success as proof of behavior on PostgreSQL or MySQL.

For subsequent behavior changes, practice TDD: first add a test that fails for
the missing behavior, implement the smallest change, and refactor with the suite
green. Keep follow-up PRs focused on one row of this roadmap.
