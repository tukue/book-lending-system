package se.lexicon.springboot_practice.controller;

import lombok.RequiredArgsConstructor;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import se.lexicon.springboot_practice.dto.BorrowRequest;
import se.lexicon.springboot_practice.dto.BorrowResponse;
import se.lexicon.springboot_practice.service.BorrowService;

import java.util.List;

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
    public ResponseEntity<List<BorrowResponse>> getMemberHistory(@PathVariable Long memberId) {
        return ResponseEntity.ok(borrowService.getMemberHistory(memberId));
    }

    @GetMapping("/overdue")
    public ResponseEntity<List<BorrowResponse>> getOverdue() {
        return ResponseEntity.ok(borrowService.getOverdueRecords());
    }
}
