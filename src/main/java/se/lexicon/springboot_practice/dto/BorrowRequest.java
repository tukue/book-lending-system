package se.lexicon.springboot_practice.dto;

import lombok.Data;
import jakarta.validation.constraints.*;

@Data
public class BorrowRequest {
    @NotNull
    @Positive
    private Long bookId;
    @NotNull
    @Positive
    private Long memberId;
    @NotNull
    @Min(1)
    @Max(365)
    private Integer borrowDays;
}
