package se.lexicon.springboot_practice.repository;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import se.lexicon.springboot_practice.entity.BorrowRecord;

public interface BorrowRecordRepository extends JpaRepository<BorrowRecord, Long> {
    @EntityGraph(attributePaths = {"book", "member"})
    Page<BorrowRecord> findByMemberId(Long memberId, Pageable pageable);

    @EntityGraph(attributePaths = {"book", "member"})
    Page<BorrowRecord> findByDueDateBeforeAndStatus(LocalDate date, BorrowRecord.BorrowStatus status,
            Pageable pageable);

    boolean existsByBookId(Long bookId);
    boolean existsByMemberId(Long memberId);

    @Query("select r.book.id from BorrowRecord r where r.id = :id")
    Optional<Long> findBookIdById(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from BorrowRecord r where r.id = :id")
    Optional<BorrowRecord> findByIdForUpdate(@Param("id") Long id);
}
