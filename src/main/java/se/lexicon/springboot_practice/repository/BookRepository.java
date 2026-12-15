package se.lexicon.springboot_practice.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import se.lexicon.springboot_practice.entity.Book;
import java.util.List;

public interface BookRepository extends JpaRepository<Book, Long> {
    List<Book> findByAvailableTrue();
}
