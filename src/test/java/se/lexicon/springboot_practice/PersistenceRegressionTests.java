package se.lexicon.springboot_practice;

import jakarta.persistence.EntityManagerFactory;
import jakarta.validation.ConstraintViolationException;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.flywaydb.core.Flyway;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;
import se.lexicon.springboot_practice.dto.BorrowRequest;
import se.lexicon.springboot_practice.entity.Book;
import se.lexicon.springboot_practice.entity.BorrowRecord;
import se.lexicon.springboot_practice.entity.Member;
import se.lexicon.springboot_practice.exception.BookNotAvailableException;
import se.lexicon.springboot_practice.repository.BookRepository;
import se.lexicon.springboot_practice.repository.BorrowRecordRepository;
import se.lexicon.springboot_practice.repository.MemberRepository;
import se.lexicon.springboot_practice.service.BookService;
import se.lexicon.springboot_practice.service.BorrowService;
import se.lexicon.springboot_practice.service.MemberService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
class PersistenceRegressionTests {
    @Autowired BookRepository books;
    @Autowired MemberRepository members;
    @Autowired BorrowRecordRepository records;
    @Autowired BorrowService lending;
    @Autowired BookService bookService;
    @Autowired MemberService memberService;
    @Autowired PlatformTransactionManager transactions;
    @Autowired EntityManagerFactory entityManagerFactory;
    @Autowired WebApplicationContext webContext;
    @Autowired ApplicationContext context;
    @Autowired Flyway flyway;
    private Book book;
    private Member member;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        records.deleteAllInBatch();
        books.deleteAllInBatch();
        members.deleteAllInBatch();
        book = newBook("Concurrency");
        member = members.save(Member.builder().name("Reader").email("reader@example.com").build());
        mvc = MockMvcBuilders.webAppContextSetup(webContext).apply(springSecurity()).build();
    }

    @Test
    void concurrentBorrowRequestsCreateOnlyOneLoan() throws Exception {
        var firstBorrowed = new CountDownLatch(1);
        var releaseCommit = new CountDownLatch(1);
        var secondStarted = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> new TransactionTemplate(transactions).execute(tx -> {
                var loan = lending.borrowBook(request(book.getId(), member.getId(), 7));
                firstBorrowed.countDown();
                await(releaseCommit);
                return loan;
            }));
            assertThat(firstBorrowed.await(10, TimeUnit.SECONDS)).isTrue();
            var second = pool.submit(() -> {
                secondStarted.countDown();
                return lending.borrowBook(request(book.getId(), member.getId(), 7));
            });
            assertThat(secondStarted.await(10, TimeUnit.SECONDS)).isTrue();
            assertThatThrownBy(() -> second.get(200, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
            releaseCommit.countDown();
            assertThat(first.get(15, TimeUnit.SECONDS)).isNotNull();
            assertThatThrownBy(() -> second.get(15, TimeUnit.SECONDS))
                    .isInstanceOf(ExecutionException.class).hasCauseInstanceOf(BookNotAvailableException.class);
            assertThat(records.count()).isEqualTo(1);
            assertThat(books.findById(book.getId()).orElseThrow().isAvailable()).isFalse();
        }
        finally {
            releaseCommit.countDown();
            pool.shutdownNow();
            assertThat(pool.awaitTermination(15, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test
    void concurrentReturnsCannotReleaseASubsequentLoan() throws Exception {
        Long loanId = lending.borrowBook(request(book.getId(), member.getId(), 7)).getRecordId();
        var firstReturned = new CountDownLatch(1);
        var releaseCommit = new CountDownLatch(1);
        var secondStarted = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> new TransactionTemplate(transactions).execute(tx -> {
                var returned = lending.returnBook(loanId);
                firstReturned.countDown();
                await(releaseCommit);
                return returned;
            }));
            assertThat(firstReturned.await(10, TimeUnit.SECONDS)).isTrue();
            var second = pool.submit(() -> {
                secondStarted.countDown();
                return lending.returnBook(loanId);
            });
            assertThat(secondStarted.await(10, TimeUnit.SECONDS)).isTrue();
            assertThatThrownBy(() -> second.get(200, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
            releaseCommit.countDown();
            assertThat(first.get(15, TimeUnit.SECONDS).getStatus()).isEqualTo("RETURNED");
            assertThatThrownBy(() -> second.get(15, TimeUnit.SECONDS))
                    .isInstanceOf(ExecutionException.class).hasCauseInstanceOf(IllegalStateException.class);
            lending.borrowBook(request(book.getId(), member.getId(), 7));
            assertThatThrownBy(() -> lending.returnBook(loanId)).isInstanceOf(IllegalStateException.class);
            assertThat(books.findById(book.getId()).orElseThrow().isAvailable()).isFalse();
        }
        finally {
            releaseCommit.countDown();
            pool.shutdownNow();
            assertThat(pool.awaitTermination(15, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test
    void borrowingRollsBackWhenMemberDoesNotExist() {
        assertThatThrownBy(() -> lending.borrowBook(request(book.getId(), Long.MAX_VALUE, 7)))
                .isInstanceOf(se.lexicon.springboot_practice.exception.ResourceNotFoundException.class);
        assertThat(books.findById(book.getId()).orElseThrow().isAvailable()).isTrue();
        assertThat(records.count()).isZero();
    }

    @Test
    void activeAndReturnedLoansPreventBookAndMemberDeletionWithConflict() throws Exception {
        Long loanId = lending.borrowBook(request(book.getId(), member.getId(), 7)).getRecordId();
        for (boolean returned : List.of(false, true)) {
            if (returned) lending.returnBook(loanId);
            for (String url : List.of("/api/books/" + book.getId(), "/api/members/" + member.getId())) {
                mvc.perform(delete(url).with(user("staff").roles("LIBRARIAN")).with(csrf()))
                        .andExpect(status().isConflict());
            }
        }
        assertThat(records.existsById(loanId)).isTrue();
        assertThat(books.existsById(book.getId())).isTrue();
        assertThat(members.existsById(member.getId())).isTrue();
    }

    @Test
    void entitiesWithoutLoanHistoryCanBeDeleted() {
        bookService.deleteBook(book.getId());
        memberService.deleteMember(member.getId());
        assertThat(books.existsById(book.getId())).isFalse();
        assertThat(members.existsById(member.getId())).isFalse();
    }

    @ParameterizedTest
    @ValueSource(ints = {-10, 0, 366, Integer.MAX_VALUE})
    void invalidDurationsAreRejectedAtHttpAndServiceBoundaries(int days) throws Exception {
        String json = "{\"bookId\":%d,\"memberId\":%d,\"borrowDays\":%d}"
                .formatted(book.getId(), member.getId(), days);
        assertInvalidBorrow(json);
        assertThatThrownBy(() -> lending.borrowBook(request(book.getId(), member.getId(), days)))
                .isInstanceOf(ConstraintViolationException.class);
        assertThat(records.count()).isZero();
        assertThat(books.findById(book.getId()).orElseThrow().isAvailable()).isTrue();
    }

    @Test
    void missingAndNonPositiveIdsAreRejected() throws Exception {
        for (String json : List.of("{}", "{\"borrowDays\":7}",
                "{\"bookId\":0,\"memberId\":1,\"borrowDays\":7}",
                "{\"bookId\":1,\"memberId\":-1,\"borrowDays\":7}")) {
            assertInvalidBorrow(json);
        }
        assertThatThrownBy(() -> lending.borrowBook(request(null, member.getId(), 7)))
                .isInstanceOf(ConstraintViolationException.class);
        assertThat(records.count()).isZero();
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 365})
    void durationBoundariesAreAccepted(int days) {
        var loan = lending.borrowBook(request(book.getId(), member.getId(), days));
        assertThat(loan.getDueDate()).isEqualTo(loan.getBorrowDate().plusDays(days));
    }

    @Test
    void historyAndOverduePagesFetchRelationshipsWithTwoStatements() {
        LocalDate today = LocalDate.now();
        for (int i = 0; i < 6; i++) {
            Book historyBook = newBook("History " + i);
            historyBook.setAvailable(false);
            books.save(historyBook);
            records.save(BorrowRecord.builder().book(historyBook).member(member)
                    .borrowDate(today.minusDays(14)).dueDate(today.minusDays(7))
                    .status(BorrowRecord.BorrowStatus.BORROWED).build());
        }
        var stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        var page = PageRequest.of(0, 2, Sort.by("id"));
        stats.clear();
        var history = lending.getMemberHistory(member.getId(), page);
        assertThat(history.getTotalElements()).isEqualTo(6);
        assertThat(history.getContent()).hasSize(2).allSatisfy(loan -> {
            assertThat(loan.getBookTitle()).startsWith("History");
            assertThat(loan.getMemberName()).isEqualTo("Reader");
        });
        assertThat(stats.getPrepareStatementCount()).isEqualTo(2);
        stats.clear();
        var overdue = lending.getOverdueRecords(page);
        assertThat(overdue.getTotalElements()).isEqualTo(6);
        assertThat(overdue.getContent()).hasSize(2);
        assertThat(stats.getPrepareStatementCount()).isEqualTo(2);
    }

    @Test
    void listEndpointsExposeStablePaginationAndCapPageSize() throws Exception {
        newBook("Second");
        newBook("Third");
        mvc.perform(get("/api/books?page=0&size=2").with(user("staff").roles("LIBRARIAN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.page").value(0)).andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3)).andExpect(jsonPath("$.totalPages").value(2));
        for (String url : List.of("/api/books", "/api/books/available", "/api/members",
                "/api/borrow/history/" + member.getId(), "/api/borrow/overdue")) {
            mvc.perform(get(url).param("size", "1000").with(user("staff").roles("LIBRARIAN")))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.size").value(100))
                    .andExpect(jsonPath("$.content").isArray());
        }
    }

    @Test
    void flywayMigrationIsRepeatableWithoutDroppingDataAndDemoSeederIsAbsent() {
        assertThat(context.containsBean("dataSeeder")).isFalse();
        assertThat(flyway.info().applied()).hasSize(1);
        assertThat(flyway.migrate().migrationsExecuted).isZero();
        assertThat(books.existsById(book.getId())).isTrue();
        assertThat(context.getEnvironment().getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("validate");
        assertThat(context.getEnvironment().getProperty("spring.jpa.open-in-view")).isEqualTo("false");
    }

    private void assertInvalidBorrow(String json) throws Exception {
        mvc.perform(post("/api/borrow").with(user("staff").roles("LIBRARIAN")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isBadRequest());
    }

    private Book newBook(String title) {
        return books.save(Book.builder().title(title).author("Author").available(true).build());
    }

    private BorrowRequest request(Long bookId, Long memberId, int days) {
        var request = new BorrowRequest();
        request.setBookId(bookId);
        request.setMemberId(memberId);
        request.setBorrowDays(days);
        return request;
    }

    private void await(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Timed out waiting for test commit");
        }
        catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(ex);
        }
    }
}
