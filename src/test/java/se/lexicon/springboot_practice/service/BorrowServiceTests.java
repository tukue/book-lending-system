package se.lexicon.springboot_practice.service;

import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.lexicon.springboot_practice.dto.BorrowRequest;
import se.lexicon.springboot_practice.entity.*;
import se.lexicon.springboot_practice.exception.*;
import se.lexicon.springboot_practice.repository.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BorrowServiceTests {
    @Mock BookRepository books;
    @Mock MemberRepository members;
    @Mock BorrowRecordRepository records;
    BorrowService service;
    BorrowRequest request;
    Book book;

    @BeforeEach
    void setUp() {
        service = new BorrowService(books, members, records);
        book = Book.builder().title("Atomic Habits").author("James Clear").available(true).build();
        request = new BorrowRequest();
        request.setBookId(1L);
        request.setMemberId(2L);
        request.setBorrowDays(14);
    }

    @Test
    void borrowingCreatesLoanAndMakesBookUnavailable() {
        when(books.findById(1L)).thenReturn(Optional.of(book));
        when(members.findById(2L)).thenReturn(Optional.of(Member.builder().name("Reader").build()));
        var response = service.borrowBook(request);
        assertThat(book.isAvailable()).isFalse();
        assertThat(response.getDueDate()).isEqualTo(response.getBorrowDate().plusDays(14));
        assertThat(response.getStatus()).isEqualTo("BORROWED");
        verify(records).save(argThat(loan -> loan.getBook() == book
                && loan.getStatus() == BorrowRecord.BorrowStatus.BORROWED));
    }

    @Test
    void unavailableBookCannotBeBorrowed() {
        book.setAvailable(false);
        when(books.findById(1L)).thenReturn(Optional.of(book));
        assertThatThrownBy(() -> service.borrowBook(request)).isInstanceOf(BookNotAvailableException.class);
        verifyNoInteractions(members, records);
        verify(books, never()).save(any());
    }

    @Test
    void invalidMemberDoesNotChangeAvailability() {
        when(books.findById(1L)).thenReturn(Optional.of(book));
        when(members.findById(2L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.borrowBook(request)).isInstanceOf(ResourceNotFoundException.class);
        assertThat(book.isAvailable()).isTrue();
        verify(records, never()).save(any());
        verify(books, never()).save(any());
    }

    @Test
    void missingBookCannotCreateLoan() {
        when(books.findById(1L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.borrowBook(request)).isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(members, records);
    }

    @Test
    void returningTwiceDoesNotReleaseBookAgain() {
        book.setAvailable(false);
        var loan = BorrowRecord.builder().book(book).member(Member.builder().name("Reader").build())
                .status(BorrowRecord.BorrowStatus.BORROWED).build();
        when(records.findById(3L)).thenReturn(Optional.of(loan));
        assertThat(service.returnBook(3L).getStatus()).isEqualTo("RETURNED");
        assertThat(loan.getReturnDate()).isNotNull();
        assertThat(book.isAvailable()).isTrue();
        book.setAvailable(false); // A later borrower now holds the book.
        assertThatThrownBy(() -> service.returnBook(3L)).isInstanceOf(IllegalStateException.class);
        assertThat(book.isAvailable()).isFalse();
        verify(records, times(1)).save(loan);
    }
}
