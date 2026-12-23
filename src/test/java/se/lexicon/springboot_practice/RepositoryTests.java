package se.lexicon.springboot_practice;

import jakarta.persistence.EntityManager;
import org.hibernate.Hibernate;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import se.lexicon.springboot_practice.entity.*;
import se.lexicon.springboot_practice.repository.*;
import static org.assertj.core.api.Assertions.*;

@DataJpaTest
class RepositoryTests {
    @Autowired BookRepository books;
    @Autowired MemberRepository members;
    @Autowired BorrowRecordRepository loans;
    @Autowired EntityManager entityManager;

    @Test
    void loanRelationshipsAndInverseHistoryLoadLazily() {
        var member = members.save(Member.builder().name("Reader").email("lazy@example.com").build());
        var book = books.save(Book.builder().title("Lazy Loading").author("Reader").available(false).build());
        var loan = loans.saveAndFlush(BorrowRecord.builder().book(book).member(member)
                .borrowDate(LocalDate.now()).dueDate(LocalDate.now().plusDays(7))
                .status(BorrowRecord.BorrowStatus.BORROWED).build());
        entityManager.clear();

        var reloaded = loans.findById(loan.getId()).orElseThrow();
        assertThat(Hibernate.isInitialized(reloaded.getBook())).isFalse();
        assertThat(Hibernate.isInitialized(reloaded.getMember())).isFalse();
        // Generated methods must not traverse associations or trigger extra queries.
        reloaded.toString();
        reloaded.hashCode();
        assertThat(Hibernate.isInitialized(reloaded.getBook())).isFalse();
        assertThat(Hibernate.isInitialized(reloaded.getMember())).isFalse();

        var loadedBook = books.findById(book.getId()).orElseThrow();
        var loadedMember = members.findById(member.getId()).orElseThrow();
        assertThat(Hibernate.isInitialized(loadedBook.getBorrowRecords())).isFalse();
        assertThat(Hibernate.isInitialized(loadedMember.getBorrowRecords())).isFalse();
        assertThat(loadedBook.getBorrowRecords()).extracting(BorrowRecord::getId).containsExactly(loan.getId());
        assertThat(loadedMember.getBorrowRecords()).extracting(BorrowRecord::getId).containsExactly(loan.getId());
    }

    @Test
    void combinedSpecificationsFilterBeforePaginationAndCount() {
        books.save(Book.builder().title("Atomic Habits").author("James Clear").available(true).build());
        books.save(Book.builder().title("Atomic Habits Workbook").author("James Clear").available(true).build());
        books.save(Book.builder().title("Atomic Habits Unavailable").author("James Clear").available(false).build());
        books.save(Book.builder().title("Other").author("James Clear").available(true).build());
        books.flush();
        entityManager.clear();
        var page = books.findAll(BookSpecifications.matching(" HABITS ", " CLEAR ", true),
                PageRequest.of(1, 1, Sort.by("title")));
        assertThat(page.getTotalElements()).isEqualTo(2);
        assertThat(page.getTotalPages()).isEqualTo(2);
        assertThat(page.getContent()).extracting(Book::getTitle).containsExactly("Atomic Habits Workbook");
    }

    @Test
    void historyRetainsRelationshipsAndOverdueQueryExcludesReturnedAndFutureLoans() {
        var member = members.save(Member.builder().name("Reader").email("history@example.com").build());
        var other = members.save(Member.builder().name("Other").email("other@example.com").build());
        var book = books.save(Book.builder().title("Atomic Habits").author("James Clear").available(false).build());
        var today = LocalDate.now();
        var overdue = loans.save(BorrowRecord.builder().book(book).member(member)
                .borrowDate(today.minusDays(14)).dueDate(today.minusDays(1))
                .status(BorrowRecord.BorrowStatus.BORROWED).build());
        loans.save(BorrowRecord.builder().book(book).member(member)
                .borrowDate(today.minusDays(14)).dueDate(today.minusDays(1)).returnDate(today)
                .status(BorrowRecord.BorrowStatus.RETURNED).build());
        loans.save(BorrowRecord.builder().book(book).member(other)
                .borrowDate(today).dueDate(today.plusDays(7)).status(BorrowRecord.BorrowStatus.BORROWED).build());
        loans.flush();
        entityManager.clear();
        var history = loans.findByMemberId(member.getId());
        entityManager.clear();
        assertThat(history).hasSize(2).allSatisfy(loan -> {
            assertThat(Hibernate.isInitialized(loan.getBook())).isTrue();
            assertThat(Hibernate.isInitialized(loan.getMember())).isTrue();
            assertThat(loan.getBook().getTitle()).isEqualTo("Atomic Habits");
            assertThat(loan.getMember().getEmail()).isEqualTo("history@example.com");
        });
        var overdueRecords = loans.findByDueDateBeforeAndStatus(today, BorrowRecord.BorrowStatus.BORROWED);
        entityManager.clear();
        assertThat(overdueRecords).allSatisfy(loan -> {
            assertThat(Hibernate.isInitialized(loan.getBook())).isTrue();
            assertThat(Hibernate.isInitialized(loan.getMember())).isTrue();
            assertThat(loan.getBook().getTitle()).isEqualTo("Atomic Habits");
            assertThat(loan.getMember().getEmail()).isEqualTo("history@example.com");
        });
        assertThat(overdueRecords)
                .extracting(BorrowRecord::getId).containsExactly(overdue.getId());
        assertThat(loans.existsByMemberIdAndStatus(member.getId(), BorrowRecord.BorrowStatus.BORROWED)).isTrue();
    }
}
