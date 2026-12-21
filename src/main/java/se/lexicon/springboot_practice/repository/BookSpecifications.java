package se.lexicon.springboot_practice.repository;

import java.util.Locale;
import org.springframework.data.jpa.domain.Specification;
import se.lexicon.springboot_practice.entity.Book;

/** Composable predicates; omitted filters impose no restriction. */
public final class BookSpecifications {
    private BookSpecifications() {}

    public static Specification<Book> matching(String title, String author, Boolean available) {
        return contains("title", title).and(contains("author", author)).and(available(available));
    }

    private static Specification<Book> contains(String attribute, String value) {
        return (root, query, cb) -> {
            if (value == null || value.isBlank()) return cb.conjunction();
            // Treat SQL LIKE wildcards as literal user input.
            String escaped = value.strip().toLowerCase(Locale.ROOT)
                    .replace("!", "!!").replace("%", "!%").replace("_", "!_");
            return cb.like(cb.lower(root.get(attribute)), "%" + escaped + "%", '!');
        };
    }

    private static Specification<Book> available(Boolean value) {
        return (root, query, cb) -> value == null
                ? cb.conjunction() : cb.equal(root.get("available"), value);
    }
}
