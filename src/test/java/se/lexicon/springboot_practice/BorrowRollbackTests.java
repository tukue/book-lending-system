package se.lexicon.springboot_practice;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import se.lexicon.springboot_practice.dto.BorrowRequest;
import se.lexicon.springboot_practice.entity.*;
import se.lexicon.springboot_practice.repository.*;
import se.lexicon.springboot_practice.service.BorrowService;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:rollback-tests;DB_CLOSE_DELAY=-1",
        "spring.security.user.password=test-password-only"})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class BorrowRollbackTests {
    @Autowired BookRepository books;
    @Autowired MemberRepository members;
    @MockitoSpyBean BorrowRecordRepository records;
    @Autowired BorrowService lending;

    @Test
    void failureToSaveLoanRollsBackAlreadyFlushedAvailabilityUpdate() {
        var book = books.saveAndFlush(Book.builder().title("Atomic Habits")
                .author("James Clear").available(true).build());
        var member = members.saveAndFlush(Member.builder().name("Reader").email("rollback@example.com").build());
        long initialCount = records.count();
        Long initialVersion = book.getVersion();
        doAnswer(invocation -> {
            books.flush(); // Execute the UPDATE in the real service transaction before failing.
            throw new DataIntegrityViolationException("Simulated loan insert failure");
        }).when(records).save(any(BorrowRecord.class));
        var request = new BorrowRequest();
        request.setBookId(book.getId());
        request.setMemberId(member.getId());
        request.setBorrowDays(7);
        assertThatThrownBy(() -> lending.borrowBook(request)).isInstanceOf(DataIntegrityViolationException.class);
        var stored = books.findById(book.getId()).orElseThrow();
        assertThat(stored.isAvailable()).isTrue();
        assertThat(stored.getVersion()).isEqualTo(initialVersion);
        assertThat(records.count()).isEqualTo(initialCount);
    }
}
