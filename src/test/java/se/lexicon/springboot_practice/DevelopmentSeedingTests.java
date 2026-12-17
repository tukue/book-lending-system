package se.lexicon.springboot_practice;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import se.lexicon.springboot_practice.repository.BookRepository;
import se.lexicon.springboot_practice.repository.BorrowRecordRepository;
import se.lexicon.springboot_practice.repository.MemberRepository;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("dev")
@SpringBootTest(properties = "spring.security.user.password=test-password-only")
class DevelopmentSeedingTests {
    @Autowired DataSeeder seeder;
    @Autowired BookRepository books;
    @Autowired MemberRepository members;
    @Autowired BorrowRecordRepository records;

    @Test
    void repeatingDevelopmentSeedingDoesNotDuplicateOrResetExistingData() {
        records.deleteAllInBatch();
        books.deleteAllInBatch();
        members.deleteAllInBatch();
        seeder.run();
        var book = books.findAll().getFirst();
        book.setAvailable(false);
        books.save(book);
        seeder.run();
        seeder.run();
        assertThat(books.count()).isEqualTo(3);
        assertThat(members.count()).isEqualTo(2);
        assertThat(books.findById(book.getId()).orElseThrow().isAvailable()).isFalse();
    }
}
