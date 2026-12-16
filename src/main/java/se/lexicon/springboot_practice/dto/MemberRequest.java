package se.lexicon.springboot_practice.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class MemberRequest {
    @NotBlank
    private String name;
    @Email
    @NotBlank
    private String email;
}
