package se.lexicon.springboot_practice;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import se.lexicon.springboot_practice.entity.Book;
import se.lexicon.springboot_practice.entity.Member;
import se.lexicon.springboot_practice.repository.BookRepository;
import se.lexicon.springboot_practice.repository.MemberRepository;

@Component
@RequiredArgsConstructor
public class DataSeeder implements CommandLineRunner {

    private final BookRepository bookRepository;
    private final MemberRepository memberRepository;

    @Override
    public void run(String... args) {
        bookRepository.save(Book.builder().title("Clean Code").author("Robert C. Martin").isbn("9780132350884").available(true).build());
        bookRepository.save(Book.builder().title("The Pragmatic Programmer").author("Andrew Hunt").isbn("9780201616224").available(true).build());
        bookRepository.save(Book.builder().title("Effective Java").author("Joshua Bloch").isbn("9780134685991").available(true).build());

        memberRepository.save(Member.builder().name("Alice").email("alice@example.com").build());
        memberRepository.save(Member.builder().name("Bob").email("bob@example.com").build());
    }
}
