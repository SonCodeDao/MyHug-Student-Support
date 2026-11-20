package edu.timeless.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CaseReplyForm {
    @NotBlank(message = "{validation.reply.required}")
    @Size(max = 1200, message = "{validation.reply.max}")
    private String body;
}
