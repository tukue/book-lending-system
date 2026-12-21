package se.lexicon.springboot_practice.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import se.lexicon.springboot_practice.dto.BookRequest;
import se.lexicon.springboot_practice.dto.BookResponse;
import se.lexicon.springboot_practice.service.BookService;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import se.lexicon.springboot_practice.dto.PageResponse;

@RestController
@RequestMapping("/api/books")
@RequiredArgsConstructor
public class BookController {

    private final BookService bookService;

    @GetMapping
    public PageResponse<BookResponse> getAllBooks(
            @RequestParam(required = false) String title,
            @RequestParam(required = false) String author,
            @RequestParam(required = false) Boolean available,
            @PageableDefault(size = 20, sort = "id") Pageable pageable) {
        return PageResponse.from(bookService.searchBooks(title, author, available, pageable));
    }

    @GetMapping("/available")
    public PageResponse<BookResponse> getAvailableBooks(
            @PageableDefault(size = 20, sort = "id") Pageable pageable) {
        return PageResponse.from(bookService.getAvailableBooks(pageable));
    }

    @GetMapping("/{id}")
    public ResponseEntity<BookResponse> getBookById(@PathVariable Long id) {
        return ResponseEntity.ok(bookService.getBookById(id));
    }

    @PostMapping
    public ResponseEntity<BookResponse> addBook(@Valid @RequestBody BookRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(bookService.addBook(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<BookResponse> updateBook(@PathVariable Long id, @Valid @RequestBody BookRequest request) {
        return ResponseEntity.ok(bookService.updateBook(id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteBook(@PathVariable Long id) {
        bookService.deleteBook(id);
        return ResponseEntity.noContent().build();
    }
}
