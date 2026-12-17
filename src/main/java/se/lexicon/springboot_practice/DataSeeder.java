package se.lexicon.springboot_practice;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.context.annotation.Profile;
import se.lexicon.springboot_practice.entity.Book;
import se.lexicon.springboot_practice.entity.Member;
import se.lexicon.springboot_practice.repository.BookRepository;
import se.lexicon.springboot_practice.repository.MemberRepository;

@Component
@Profile("dev & !prod")
@RequiredArgsConstructor
public class DataSeeder implements CommandLineRunner {

    private final BookRepository bookRepository;
    private final MemberRepository memberRepository;

    @Override
    public void run(String... args) {
        seedBook(Book.builder().title("Clean Code").author("Robert C. Martin").isbn("9780132350884").available(true).build());
        seedBook(Book.builder().title("The Pragmatic Programmer").author("Andrew Hunt").isbn("9780201616224").available(true).build());
        seedBook(Book.builder().title("Effective Java").author("Joshua Bloch").isbn("9780134685991").available(true).build());

        seedMember(Member.builder().name("Alice").email("alice@example.com").build());
        seedMember(Member.builder().name("Bob").email("bob@example.com").build());
    }
    private void seedBook(Book book) {
        if (!bookRepository.existsByIsbn(book.getIsbn())) {
            bookRepository.save(book);
        }
    }

    private void seedMember(Member member) {
        if (!memberRepository.existsByEmail(member.getEmail())) {
            memberRepository.save(member);
        }
    }
}
