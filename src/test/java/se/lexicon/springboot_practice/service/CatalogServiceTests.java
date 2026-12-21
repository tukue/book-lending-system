package se.lexicon.springboot_practice.service;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import se.lexicon.springboot_practice.entity.*;
import se.lexicon.springboot_practice.repository.*;
import se.lexicon.springboot_practice.exception.ResourceNotFoundException;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class CatalogServiceTests {
    @Test
    void borrowedBookCannotBeDeleted() {
        var books = mock(BookRepository.class);
        var loans = mock(BorrowRecordRepository.class);
        when(books.findById(1L)).thenReturn(Optional.of(Book.builder().title("Atomic Habits").build()));
        when(loans.existsByBookIdAndStatus(1L, BorrowRecord.BorrowStatus.BORROWED)).thenReturn(true);
        assertThatThrownBy(() -> new BookService(books, loans).deleteBook(1L))
                .isInstanceOf(IllegalStateException.class);
        verify(books, never()).delete(any(Book.class));
    }

    @Test
    void memberWithActiveLoanCannotBeDeleted() {
        var members = mock(MemberRepository.class);
        var loans = mock(BorrowRecordRepository.class);
        when(members.findById(1L)).thenReturn(Optional.of(Member.builder().name("Reader").build()));
        when(loans.existsByMemberIdAndStatus(1L, BorrowRecord.BorrowStatus.BORROWED)).thenReturn(true);
        assertThatThrownBy(() -> new MemberService(members, loans).deleteMember(1L))
                .isInstanceOf(IllegalStateException.class);
        verify(members, never()).delete(any());
    }

    @Test
    void missingMemberReturnsDomainError() {
        var members = mock(MemberRepository.class);
        when(members.findById(1L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> new MemberService(members, mock(BorrowRecordRepository.class))
                .getMemberById(1L)).isInstanceOf(ResourceNotFoundException.class);
    }
}
