package se.lexicon.springboot_practice.service;

import lombok.RequiredArgsConstructor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.validation.annotation.Validated;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.lexicon.springboot_practice.dto.BorrowRequest;
import se.lexicon.springboot_practice.dto.BorrowResponse;
import se.lexicon.springboot_practice.entity.Book;
import se.lexicon.springboot_practice.entity.BorrowRecord;
import se.lexicon.springboot_practice.entity.BorrowRecord.BorrowStatus;
import se.lexicon.springboot_practice.entity.Member;
import se.lexicon.springboot_practice.exception.BookNotAvailableException;
import se.lexicon.springboot_practice.exception.ResourceNotFoundException;
import se.lexicon.springboot_practice.repository.BookRepository;
import se.lexicon.springboot_practice.repository.BorrowRecordRepository;
import se.lexicon.springboot_practice.repository.MemberRepository;

import java.time.LocalDate;

@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class BorrowService {

    private final BookRepository bookRepository;
    private final MemberRepository memberRepository;
    private final BorrowRecordRepository borrowRecordRepository;

    public BorrowResponse borrowBook(@Valid @NotNull BorrowRequest request) {
        Book book = bookRepository.findByIdForUpdate(request.getBookId())
                .orElseThrow(() -> new ResourceNotFoundException("Book not found with id: " + request.getBookId()));

        if (!book.isAvailable()) {
            throw new BookNotAvailableException("Book '" + book.getTitle() + "' is not available");
        }

        Member member = memberRepository.findByIdForUpdate(request.getMemberId())
                .orElseThrow(() -> new ResourceNotFoundException("Member not found with id: " + request.getMemberId()));

        book.setAvailable(false);

        LocalDate today = LocalDate.now();
        BorrowRecord record = BorrowRecord.builder()
                .book(book)
                .member(member)
                .borrowDate(today)
                .dueDate(today.plusDays(request.getBorrowDays()))
                .status(BorrowStatus.BORROWED)
                .build();

        borrowRecordRepository.save(record);
        return toResponse(record);
    }

    public BorrowResponse returnBook(Long recordId) {
        // Lock the book first on every lending path. Read only its ID before locking
        // so the persistence context cannot retain a stale loan or availability state.
        Long bookId = borrowRecordRepository.findBookIdById(recordId)
                .orElseThrow(() -> new ResourceNotFoundException("Borrow record not found with id: " + recordId));
        Book book = bookRepository.findByIdForUpdate(bookId)
                .orElseThrow(() -> new ResourceNotFoundException("Book not found with id: " + bookId));
        BorrowRecord record = borrowRecordRepository.findByIdForUpdate(recordId)
                .orElseThrow(() -> new ResourceNotFoundException("Borrow record not found with id: " + recordId));

        if (record.getStatus() == BorrowStatus.RETURNED) {
            throw new IllegalStateException("Borrow record " + recordId + " has already been returned");
        }

        record.setReturnDate(LocalDate.now());
        record.setStatus(BorrowStatus.RETURNED);
        book.setAvailable(true);

        return toResponse(record);
    }

    @Transactional(readOnly = true)
    public Page<BorrowResponse> getMemberHistory(Long memberId, Pageable pageable) {
        return borrowRecordRepository.findByMemberId(memberId, pageable).map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public Page<BorrowResponse> getOverdueRecords(Pageable pageable) {
        return borrowRecordRepository.findByDueDateBeforeAndStatus(LocalDate.now(), BorrowStatus.BORROWED,
                pageable).map(this::toResponse);
    }

    private BorrowResponse toResponse(BorrowRecord record) {
        return BorrowResponse.builder()
                .recordId(record.getId())
                .bookTitle(record.getBook().getTitle())
                .memberName(record.getMember().getName())
                .borrowDate(record.getBorrowDate())
                .dueDate(record.getDueDate())
                .status(record.getStatus().name())
                .build();
    }
}
