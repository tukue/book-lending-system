package se.lexicon.springboot_practice.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import se.lexicon.springboot_practice.entity.BorrowRecord;
import java.time.LocalDate;
import java.util.List;

public interface BorrowRecordRepository extends JpaRepository<BorrowRecord, Long> {
    @EntityGraph(attributePaths = {"book", "member"})
    List<BorrowRecord> findByMemberId(Long memberId);
    @EntityGraph(attributePaths = {"book", "member"})
    List<BorrowRecord> findByDueDateBeforeAndStatus(LocalDate date, BorrowRecord.BorrowStatus status);
    boolean existsByBookIdAndStatus(Long bookId, BorrowRecord.BorrowStatus status);
    boolean existsByMemberIdAndStatus(Long memberId, BorrowRecord.BorrowStatus status);
}
