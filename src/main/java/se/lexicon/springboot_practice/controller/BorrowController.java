package se.lexicon.springboot_practice.controller;

import lombok.RequiredArgsConstructor;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import se.lexicon.springboot_practice.dto.BorrowRequest;
import se.lexicon.springboot_practice.dto.BorrowResponse;
import se.lexicon.springboot_practice.service.BorrowService;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import se.lexicon.springboot_practice.dto.PageResponse;

@RestController
@RequestMapping("/api/borrow")
@RequiredArgsConstructor
public class BorrowController {

    private final BorrowService borrowService;

    @PostMapping
    public ResponseEntity<BorrowResponse> borrowBook(@Valid @RequestBody BorrowRequest request) {
        return ResponseEntity.ok(borrowService.borrowBook(request));
    }

    @PutMapping("/return/{recordId}")
    public ResponseEntity<BorrowResponse> returnBook(@PathVariable Long recordId) {
        return ResponseEntity.ok(borrowService.returnBook(recordId));
    }

    @GetMapping("/history/{memberId}")
    public PageResponse<BorrowResponse> getMemberHistory(@PathVariable Long memberId,
            @PageableDefault(size = 20, sort = "id") Pageable pageable) {
        return PageResponse.from(borrowService.getMemberHistory(memberId, pageable));
    }

    @GetMapping("/overdue")
    public PageResponse<BorrowResponse> getOverdue(
            @PageableDefault(size = 20, sort = "id") Pageable pageable) {
        return PageResponse.from(borrowService.getOverdueRecords(pageable));
    }
}
