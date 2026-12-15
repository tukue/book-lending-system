package se.lexicon.springboot_practice.dto;

import lombok.Data;

@Data
public class BorrowRequest {
    private Long bookId;
    private Long memberId;
    private int borrowDays;
}
