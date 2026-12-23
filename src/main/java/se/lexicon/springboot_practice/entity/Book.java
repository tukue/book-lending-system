package se.lexicon.springboot_practice.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import lombok.*;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "books")
@Getter
@Setter
@ToString
@NoArgsConstructor
public class Book {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Setter(AccessLevel.NONE)
    @Version
    private Long version;

    @NotBlank
    @Column(nullable = false)
    private String title;

    @NotBlank
    @Column(nullable = false)
    private String author;

    @Column(unique = true)
    private String isbn;

    @Column(nullable = false)
    private boolean available = true;

    // BorrowRecord.book owns the foreign key; loan history has an independent lifecycle.
    @OneToMany(mappedBy = "book")
    @ToString.Exclude
    private List<BorrowRecord> borrowRecords = new ArrayList<>();

    @Builder
    public Book(String title, String author, String isbn, boolean available) {
        this.title = title;
        this.author = author;
        this.isbn = isbn;
        this.available = available;
    }

    @Override
    public final boolean equals(Object other) {
        if (this == other) return true;
        return other instanceof Book book && getId() != null && getId().equals(book.getId());
    }

    @Override
    public final int hashCode() {
        // Stable before persistence and after updates; also shared by JPA proxies.
        return Book.class.hashCode();
    }
}
