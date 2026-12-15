package se.lexicon.springboot_practice.service;

import lombok.RequiredArgsConstructor;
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
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class BorrowService {

    private final BookRepository bookRepository;
    private final MemberRepository memberRepository;
    private final BorrowRecordRepository borrowRecordRepository;

    public BorrowResponse borrowBook(BorrowRequest request) {
        Book book = bookRepository.findById(request.getBookId())
                .orElseThrow(() -> new ResourceNotFoundException("Book not found with id: " + request.getBookId()));

        if (!book.isAvailable()) {
            throw new BookNotAvailableException("Book '" + book.getTitle() + "' is not available");
        }

        Member member = memberRepository.findById(request.getMemberId())
                .orElseThrow(() -> new ResourceNotFoundException("Member not found with id: " + request.getMemberId()));

        book.setAvailable(false);
        bookRepository.save(book);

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
        BorrowRecord record = borrowRecordRepository.findById(recordId)
                .orElseThrow(() -> new ResourceNotFoundException("Borrow record not found with id: " + recordId));

        if (record.getStatus() == BorrowStatus.RETURNED) {
            throw new IllegalStateException("Borrow record " + recordId + " has already been returned");
        }

        record.setReturnDate(LocalDate.now());
        record.setStatus(BorrowStatus.RETURNED);
        record.getBook().setAvailable(true);

        bookRepository.save(record.getBook());
        borrowRecordRepository.save(record);
        return toResponse(record);
    }

    public List<BorrowResponse> getMemberHistory(Long memberId) {
        return borrowRecordRepository.findByMemberId(memberId)
                .stream().map(this::toResponse).toList();
    }

    public List<BorrowResponse> getOverdueRecords() {
        return borrowRecordRepository.findByDueDateBeforeAndStatus(LocalDate.now(), BorrowStatus.BORROWED)
                .stream().map(this::toResponse).toList();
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
