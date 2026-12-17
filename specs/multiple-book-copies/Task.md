# Gradual implementation tasks

Status: Planned. No implementation tasks are complete.

References: [requirements](requirements.md) and [design](design.md).

Work through the phases in order. Check off a task only after its validation
passes. Keep changes in focused commits and record test results in each commit
or pull request. Phases 2–5 change the same persistence contract: develop them
on one feature branch and release them together, after the final verification.
Intermediate commits need not be deployable; do not deploy a partial schema/model
transition.

## Phase 1 — Establish the baseline

- [ ] Run the existing suite against H2 and the dedicated MySQL test database;
      record existing failures before changing implementation.
- [ ] Review current lending, deletion, security and query-count tests; map the
      acceptance criteria to tests that will be added or adapted.
- [ ] Create V1 migration fixtures covering a never-borrowed book, returned loans,
      a current loan, and a legacy `OVERDUE` loan.
- [ ] Add inconsistent fixtures for multiple active loans and availability flags
      that disagree with loan state.

Checkpoint: Baseline results and representative upgrade fixtures are available.

## Phase 2 — Migrate inventory and history (R2, R4, R12)

- [ ] Implement pre-migration consistency validation for H2 and MySQL.
- [ ] Add vendor-specific V2 migrations; leave V1 unchanged.
- [ ] Create `book_copies`, its constraints, case-sensitive unique barcode and
      `(book_id, status, id)` index.
- [ ] Backfill one copy per book using `LEGACY-BOOK-{bookId}` and validated status.
- [ ] Backfill mandatory loan `copy_id` references, then remove old loan `book_id`
      and book `available` columns and their obsolete constraints/indexes.
- [ ] Test fresh installs and V1 upgrades on both vendors; assert retained IDs,
      dates, history, associations and statuses.
- [ ] Verify inconsistent fixtures fail before destructive changes; document
      recovery behavior when MySQL DDL partially commits.

Checkpoint: Database migration tests pass independently of application mappings.

## Phase 3 — Adapt entities and lending (R1, R4–R7, R9–R10)

- [ ] Add `BookCopy` and repository operations for parent-scoped lookup, locking,
      deterministic available-copy selection and history checks.
- [ ] Remove persisted availability from `Book`; map `BorrowRecord.copy`.
- [ ] Update loan fetch graphs and history queries to use `copy.book`.
- [ ] Implement borrowing with lock order book → copy → member.
- [ ] Implement returns with scalar ID lookup and lock order book → copy → loan.
- [ ] Preserve handling of `BORROWED`, `OVERDUE` and `RETURNED` loan states.
- [ ] Add `bookId`, `copyId` and `barcode` to loan responses.
- [ ] Adapt book deletion checks and preserve member deletion/history protection.
- [ ] Adapt affected fixtures and seeding enough for application startup and
      lending tests to use the new schema.
- [ ] Verify independent borrowing/returns, no-copy conflicts, duplicate returns,
      history retention and transactional rollback after a failed borrow.

Checkpoint: Application starts with schema validation; lending and history tests pass.

## Phase 4 — Expose copy management (R2–R3, R10–R11)

- [ ] Add copy request/response DTOs, service and controller.
- [ ] Implement register/list/delete endpoints from the design, including 201
      Location headers and paginated inventory responses.
- [ ] Trim and validate immutable barcodes; translate uniqueness conflicts to 409.
- [ ] Lock the parent book on inventory mutations; reject deletion with history.
- [ ] Put librarian-only copy route rules before broad catalog GET matchers.
- [ ] Verify barcode bounds, whitespace normalization, case sensitivity, missing
      resources, cross-book copy IDs and duplicate barcodes on both vendors.
- [ ] Verify authentication, librarian authorization and CSRF enforcement for
      copy endpoints, including restricted inventory GET requests.

Checkpoint: Librarians can manage copies through validated and protected endpoints.

## Phase 5 — Return catalog availability (R1, R8)

- [ ] Add `totalCopies` and `availableCopies` to book DTOs; derive `available`.
- [ ] Aggregate counts for each page in a bounded query; handle empty pages and
      zero-copy titles.
- [ ] Replace the available-books query with an available-copy existence filter
      and matching pagination count query.
- [ ] Validate supported scalar sort fields; keep aggregate-count sorting out of scope.
- [ ] Verify book creation starts with zero copies and requires registration
      before the first loan.
- [ ] Test catalog/detail counts after copy creation, borrowing, return and deletion;
      verify pagination totals and bounded catalog/history query counts.

Checkpoint: Catalog availability reflects physical inventory without per-row queries.

## Phase 6 — Verify races and integration (R1–R12)

- [ ] Race two borrowers against one copy: one succeeds and one receives 409.
- [ ] Race two borrowers against two copies: both succeed with different copy IDs.
- [ ] Race duplicate returns and return/borrow operations; assert committed copy
      states and active-loan counts remain consistent.
- [ ] Race duplicate barcode registration across books; one succeeds and one
      receives 409 through the database uniqueness constraint.
- [ ] Exercise copy/book/member deletion racing with borrowing and verify retained
      history and foreign-key integrity.
- [ ] Verify development seeding is idempotent and preserves existing copy status.
- [ ] Run the complete H2 and MySQL suites and resolve regressions.
- [ ] Review every acceptance criterion in `requirements.md` against test evidence.

Checkpoint: Both database suites pass, including deterministic concurrency tests.

## Phase 7 — Document and prepare release

- [ ] Update README with inventory endpoints, DTO examples, zero-copy book
      creation, roles and the create-book → register-copy → borrow workflow.
- [ ] Document backup, maintenance window, migration validation, failed-migration
      recovery and restore-based rollback.
- [ ] Rehearse the upgrade against a restored V1 database and verify application
      startup, migrated history and inventory counts.
- [ ] Review the final diff and test evidence; mark requirement/design status as
      implemented only when the definition of done is satisfied.

Checkpoint: The complete feature is ready for one coordinated deployment.
