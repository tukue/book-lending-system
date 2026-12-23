package se.lexicon.springboot_practice;

import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.UnexpectedRollbackException;
import jakarta.persistence.OptimisticLockException;
import org.springframework.transaction.support.TransactionTemplate;
import se.lexicon.springboot_practice.dto.BorrowRequest;
import se.lexicon.springboot_practice.entity.Book;
import se.lexicon.springboot_practice.entity.Member;
import se.lexicon.springboot_practice.repository.BookRepository;
import se.lexicon.springboot_practice.repository.BorrowRecordRepository;
import se.lexicon.springboot_practice.repository.MemberRepository;
import se.lexicon.springboot_practice.service.BorrowService;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:optimistic-borrow-tests;DB_CLOSE_DELAY=-1",
        "spring.security.user.password=test-password-only"})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ConcurrentBorrowingTests {
    @Autowired BookRepository books;
    @Autowired MemberRepository members;
    @Autowired BorrowRecordRepository records;
    @Autowired BorrowService lending;
    @Autowired PlatformTransactionManager transactions;

    @Test
    void onlyOneBorrowCommitsWhenBothTransactionsReadAvailableBook() throws Exception {
        var book = books.saveAndFlush(Book.builder().title("Atomic Habits")
                .author("James Clear").available(true).build());
        assertThat(book.getVersion()).isEqualTo(0L);
        var member = members.saveAndFlush(Member.builder().name("Reader")
                .email("concurrent-reader@example.com").build());
        var secondMember = members.saveAndFlush(Member.builder().name("Second reader")
                .email("second-concurrent-reader@example.com").build());
        var memberIds = List.of(member.getId(), secondMember.getId());
        long initialLoans = records.count();
        var bothRead = new CyclicBarrier(2);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var tasks = java.util.stream.IntStream.range(0, 2).mapToObj(i ->
                    pool.submit(() -> attemptBorrow(book.getId(), memberIds.get(i), bothRead))).toList();
            var outcomes = List.of(tasks.get(0).get(15, TimeUnit.SECONDS),
                    tasks.get(1).get(15, TimeUnit.SECONDS));
            assertThat(outcomes).containsExactlyInAnyOrder("committed", "optimistic conflict");
            assertThat(records.count()).isEqualTo(initialLoans + 1);
            var stored = books.findById(book.getId()).orElseThrow();
            assertThat(records.findAll().stream().filter(loan -> loan.getBook().getId().equals(book.getId())
                    && loan.getStatus() == se.lexicon.springboot_practice.entity.BorrowRecord.BorrowStatus.BORROWED)
                    .count()).isEqualTo(1);
            assertThat(stored.isAvailable()).isFalse();
            assertThat(stored.getVersion()).isEqualTo(1L);
        }
        finally {
            pool.shutdownNow();
            assertThat(pool.awaitTermination(15, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test
    void bookIdentityAndHashSetMembershipSurvivePersistenceAndVersionChanges() {
        var original = Book.builder().title("Identity").author("Writer").available(true).build();
        var anotherNewBook = Book.builder().title("Identity").author("Writer").available(true).build();
        assertThat(original).isNotEqualTo(anotherNewBook);
        var set = new java.util.HashSet<Book>();
        set.add(original);
        assertThat(original.getVersion()).isNull();
        books.saveAndFlush(original);
        assertThat(original.getVersion()).isEqualTo(0L);
        assertThat(set).contains(original);
        var updated = books.findById(original.getId()).orElseThrow();
        updated.setTitle("Updated identity");
        updated.setAvailable(false);
        updated = books.saveAndFlush(updated);
        assertThat(updated.getVersion()).isGreaterThan(original.getVersion());
        assertThat(original).isEqualTo(updated);
        assertThat(set).contains(updated);
        Long id = original.getId();
        new TransactionTemplate(transactions).executeWithoutResult(tx -> {
            var proxy = books.getReferenceById(id);
            assertThat(proxy).isEqualTo(original);
            assertThat(original).isEqualTo(proxy);
            assertThat(proxy.hashCode()).isEqualTo(original.hashCode());
        });
    }

    private String attemptBorrow(Long bookId, Long memberId, CyclicBarrier bothRead) {
        try {
            new TransactionTemplate(transactions).executeWithoutResult(tx -> {
                // Each thread has its own persistence context. Retain the same version
                // in both contexts before either service call can update availability.
                assertThat(books.findById(bookId).orElseThrow().isAvailable()).isTrue();
                try {
                    bothRead.await(10, TimeUnit.SECONDS);
                }
                catch (Exception ex) {
                    throw new IllegalStateException("Could not synchronize concurrent reads", ex);
                }
                var request = new BorrowRequest();
                request.setBookId(bookId);
                request.setMemberId(memberId);
                request.setBorrowDays(7);
                lending.borrowBook(request);
            });
            return "committed";
        }
        catch (OptimisticLockingFailureException ex) {
            return "optimistic conflict";
        }
        catch (UnexpectedRollbackException ex) {
            for (Throwable cause = ex.getCause(); cause != null; cause = cause.getCause()) {
                if (cause instanceof OptimisticLockingFailureException || cause instanceof OptimisticLockException) {
                    return "optimistic conflict";
                }
            }
            throw ex;
        }
    }
}
