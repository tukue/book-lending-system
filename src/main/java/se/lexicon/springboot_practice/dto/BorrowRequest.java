package se.lexicon.springboot_practice.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

@Data
public class BorrowRequest {
    @NotNull
    @Positive
    private Long bookId;

    @NotNull
    @Positive
    private Long memberId;

    @Min(1)
    @Max(365)
    private int borrowDays;
}
