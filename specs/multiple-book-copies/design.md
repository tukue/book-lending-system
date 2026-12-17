# Multiple book copies: implementation design

Status: Proposed. Implements [requirements.md](requirements.md).

## Model and persistence

Keep `Book` as the catalog entity and remove its persisted `available` field.
Introduce `BookCopy` with generated `id`, a lazy mandatory `book` relationship,
`barcode` (VARCHAR(64), unique, case-sensitive), and string-enumerated `status`
(`AVAILABLE`, `ON_LOAN`). Index `(book_id, status, id)` for inventory selection.
Use a binary/case-sensitive barcode collation in the MySQL migration and verify
equivalent H2 behavior. Do not rely on an application uniqueness check alone.

Replace `BorrowRecord.book` with a mandatory lazy `copy` relationship through
`copy_id`. Reach catalog metadata through `record.copy.book`. Keep member, dates,
and loan status unchanged. Treat both `BORROWED` and legacy `OVERDUE` records as
active; `RETURNED` is inactive. Retain all historical records.

Use foreign keys without cascading deletes. Avoid generated relationship-based
`equals`, `hashCode`, or `toString` methods on the new entity.

## API changes

| Operation | Contract |
| --- | --- |
| `POST /api/books/{bookId}/copies` | Librarian; `{ "barcode": "COPY-0001" }`; 201 with copy DTO and Location header. |
| `GET /api/books/{bookId}/copies` | Librarian; paginated copy DTOs with `id`, `bookId`, `barcode`, and `status`. |
| `DELETE /api/books/{bookId}/copies/{copyId}` | Librarian; 204 if the copy has no history; 404 if absent or belongs to another book; 409 for history conflicts. |
| Existing catalog endpoints | Add `totalCopies` and `availableCopies`; derive existing `available` boolean. New books start with zero copies. |
| `POST /api/borrow` | Preserve request DTO and 200 response; select a copy internally. |
| Existing loan endpoints | Add `bookId`, `copyId`, and `barcode` to `BorrowResponse`. |

Introduce `BookCopyRequest`, `BookCopyResponse`, `BookCopyRepository`,
`BookCopyService`, and `BookCopyController`. Validate and trim barcodes at the
service boundary. Translate database uniqueness races to 409 using the existing
exception handling conventions. DTOs never expose JPA entities.

Security rules for `/api/books/**` currently allow authenticated GET requests
before applying librarian restrictions. Add explicit copy-route matchers before
that broad GET rule so inventory reads require `LIBRARIAN`. Preserve CSRF checks.

## Transactions and lock order

Retain the existing book-first locking strategy. Every inventory mutation for a
title must first acquire its book's `PESSIMISTIC_WRITE` lock. This serializes
selection within one title and is a deliberate simplicity/throughput tradeoff.
Requests for different titles can proceed independently.

Use a consistent order: book, copy, then member for borrowing or loan for returns.
Existing member deletion locks the member and checks history; it must not acquire
book/copy locks afterward. Review all affected paths for reverse lock acquisition.

Borrow transaction:

1. Lock the requested book; return 404 if absent.
2. Select the lowest-ID available copy with a bounded query and lock it. If none
   exists, return 409. Do not load all copies or use `SKIP LOCKED` semantics.
3. Lock and validate the member using the existing repository operation.
4. Set the copy to `ON_LOAN` and insert the loan atomically.

Return transaction:

1. Read only scalar copy/book IDs for the loan to avoid caching stale entities.
2. Lock the book, copy, and loan in that order; revalidate their associations.
3. Reject an already returned loan with 409; otherwise set the return date, mark
   the loan `RETURNED`, and set the copy `AVAILABLE` in the same transaction.

Registration and copy deletion also lock the parent book. Copy deletion locks
the copy before checking all loan history. Book deletion locks the book and checks
for copies and historical references. Keep member deletion/history retention rules.
Database foreign keys provide additional protection against invalid references;
active-loan uniqueness relies on the shared locking protocol, so every lending
writer must use this service path.

## Catalog and history queries

Fetch a page of books first, then aggregate total/available counts in one query
for the page's IDs. Map DTOs within the read transaction; skip the aggregate query
for an empty page. For available-books pagination, filter using `exists` on an
available copy and provide a matching count query. Do not page a collection fetch
join, which can duplicate books or force pagination in memory.

Fetch loan associations through `copy`, `copy.book`, and `member` with entity
graphs or equivalent joins. Update history checks to traverse `copy.book.id`.
Retain bounded query counts and test pagination totals with multiple copies.
Restrict sorting to supported scalar book/copy fields; aggregate-count sorting
is outside this iteration.

## Flyway migration

Add vendor-specific V2 migrations under the existing H2 and MySQL directories;
leave V1 unchanged. This is a coordinated maintenance-window upgrade: old and new
application versions must not run against the schema simultaneously.

1. Back up the database and stop writers. Before destructive schema changes,
   validate that each book has at most one active loan and its `available` flag
   agrees with whether an active loan exists. Fail explicitly on inconsistencies.
   Implement validation using vendor-supported SQL guard statements or a Flyway
   Java migration; verify failure behavior for each database.
2. Create `book_copies` with status checks, unique barcode constraint, foreign key
   and selection index. Insert one copy per book with deterministic barcode
   `LEGACY-BOOK-{bookId}` and status derived from validated active loans.
3. Add nullable `borrow_record.copy_id`, backfill by joining copies to books,
   verify no loan is unmatched, then enforce NOT NULL and its foreign key/index.
4. Drop the old loan book foreign key/index and `book_id`; drop `books.available`.
   Preserve existing loan status/date constraints and member indexes.
5. Start the new application with Hibernate schema validation and verify counts,
   history and availability before reopening writes.

MySQL DDL may commit partially. Rehearse on a restored backup and document recovery
from a failed migration; do not assume transactional rollback of the whole script.
Rollback after a successful upgrade requires restoring the backup and old binary,
since multiple copies cannot be represented losslessly in the old schema.

## Implementation sequence

1. Implement migration and V1-to-V2 fixtures for both database vendors.
2. Introduce copy entity/repository, update loan mapping and repository queries.
3. Implement inventory operations and adapt borrow/return transactions.
4. Update catalog projections, DTOs, controllers, authorization and error mapping.
5. Update development seeding to create copies by stable barcode without resetting
   existing lending status. Adapt current fixtures and regression tests.
6. Complete concurrency/security/migration coverage and update README examples.

## Verification

Extend the existing persistence and security integration suites. Cover every
acceptance criterion in the requirements, including zero-copy titles, last-copy
deletion, returned and legacy overdue loans, cross-book copy IDs, barcode length
and case sensitivity, and concurrent duplicate registration. Use independent
transactions and coordinated threads for lending/return races; assert both HTTP
or service outcomes and committed database invariants.

Run the existing Maven test suite against H2 and the dedicated MySQL test database
used by CI. Add explicit migration upgrade tests, since fresh-schema startup alone
does not validate preservation of V1 data. Verify bounded history/catalog query
counts and retained security/CSRF behavior. Documentation creation itself requires
no application code changes or runtime tests.
