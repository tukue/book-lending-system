# Multiple physical copies of a book

Status: Proposed; implementation has not started.

## Goal

Allow the library to own and lend multiple physical copies of the same title.
Today, `Book` combines catalog metadata with a single availability flag and has
a unique ISBN. Borrowing one book therefore makes the entire title unavailable.

## Scope

Separate catalog metadata (`Book`) from lendable inventory (`BookCopy`). Support
copy registration, inventory listing, borrowing, returns, availability counts,
and migration of existing loan history on both H2 and MySQL.

Reservations, renewals, fines, lost/damaged copy workflows, member self-service,
and AI features are outside this change.

## Functional requirements

| ID | Requirement |
| --- | --- |
| R1 | A book retains its title, author, and optional unique ISBN. It may have zero or more copies. Creating a book creates catalog metadata only; copies are registered separately. |
| R2 | Each copy belongs to exactly one book and has a globally unique, immutable barcode and a status of `AVAILABLE` or `ON_LOAN`. Copy creation accepts only a barcode; the server sets `AVAILABLE`. |
| R3 | Librarians can register and list copies for a book and delete a copy with no loan history. Copy reassignment and barcode changes are unsupported. |
| R4 | Each loan references exactly one physical copy and one member. All past loans remain accessible after migration. |
| R5 | Existing borrow requests continue accepting `bookId`, `memberId`, and `borrowDays`. The server chooses an available copy deterministically by lowest copy ID. Borrowing a specific barcode is outside this iteration. |
| R6 | Borrowing sets only the selected copy to `ON_LOAN`. Returning a loan sets only its copy to `AVAILABLE`. A second return receives HTTP 409. |
| R7 | A copy has at most one active loan. Concurrent requests must never lend the same copy twice. With two available copies, two valid concurrent requests can both succeed. No available copy results in HTTP 409. |
| R8 | Catalog responses include `totalCopies` and `availableCopies`. Preserve `available` as a derived value: `availableCopies > 0`. The available-books endpoint returns only titles with at least one available copy. |
| R9 | Loan responses include `bookId`, `copyId`, and `barcode` alongside existing fields. Member history and overdue responses identify the borrowed copy. |
| R10 | Deleting a copy with any loan history returns 409. Deleting a book with any copy or loan history returns 409; no cascading deletion of inventory or history is allowed. Existing member history protection remains in place. |
| R11 | Existing book-copy management and lending operations remain librarian-only. Authenticated catalog readers may see aggregate availability, but copy inventory and barcodes are librarian-only. |
| R12 | Migration creates one copy per existing book, preserves book/member/loan IDs and dates, and links every existing loan to that book's migrated copy. It must reject inconsistent lending data rather than silently repair it. |

## Validation and API behavior

- Barcodes are trimmed, case-sensitive, nonblank, and at most 64 characters.
  Uniqueness applies to the trimmed value; MySQL and H2 must agree on case sensitivity.
- Preserve positive IDs, loan periods of 1–365 days, existing page envelopes,
  page-size limits, CSRF protection, and authentication behavior.
- Return 400 for malformed input, 404 for missing books, copies, members or loans,
  and 409 for duplicate barcodes, inventory/history conflicts or unavailable copies.
- Preserve existing endpoint paths and borrow request shape. Catalog creation now
  requires a separate copy registration before lending; document this behavior change.

## Acceptance criteria

1. Register two copies for one ISBN, borrow both to different members, and observe
   availability counts of 2, 1, then 0. A third borrow returns 409.
2. Return one loan: only that copy becomes available and counts become 2 total,
   1 available. A duplicate return returns 409 without changing counts.
3. Race borrowers against one copy: exactly one loan succeeds. Race two borrowers
   against two copies: both succeed with different copy IDs.
4. History and overdue results include the correct copy without one extra query
   per response row. Pagination totals count books or loans, not joined copy rows.
5. A duplicate normalized barcode returns 409, including concurrent registrations.
6. Inventory management rejects unauthorized callers and deletion preserves history.
7. Upgrade representative V1 databases on H2 and MySQL, including returned loans
   followed by a current loan. Verify preserved IDs, dates, associations and counts.
8. Reject migration fixtures with multiple active loans for one book, or availability
   inconsistent with active loans. Fresh databases also migrate successfully.

## Definition of done

All requirements have implementation and acceptance-test coverage where applicable;
H2 and MySQL CI pass; development seed data registers copies idempotently; README
documents inventory endpoints, changed book creation, responses and upgrade steps.
