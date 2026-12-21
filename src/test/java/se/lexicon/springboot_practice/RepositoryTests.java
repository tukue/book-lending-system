package se.lexicon.springboot_practice;

import jakarta.persistence.EntityManager;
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
        assertThat(loans.findByMemberId(member.getId())).hasSize(2).allSatisfy(loan -> {
            assertThat(loan.getBook().getTitle()).isEqualTo("Atomic Habits");
            assertThat(loan.getMember().getEmail()).isEqualTo("history@example.com");
        });
        assertThat(loans.findByDueDateBeforeAndStatus(today, BorrowRecord.BorrowStatus.BORROWED))
                .extracting(BorrowRecord::getId).containsExactly(overdue.getId());
        assertThat(loans.existsByMemberIdAndStatus(member.getId(), BorrowRecord.BorrowStatus.BORROWED)).isTrue();
    }
}
