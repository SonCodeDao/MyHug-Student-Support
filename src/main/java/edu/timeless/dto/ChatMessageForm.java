package edu.timeless.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ChatMessageForm {
    private Long conversationId;
    private Long retryMessageId;

    @NotBlank(message = "{validation.assistant.questionRequired}")
    @Size(max = 1200, message = "{validation.assistant.questionMax}")
    private String message;
}
