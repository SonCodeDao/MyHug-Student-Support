package edu.myhug.dto;

import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.springframework.web.multipart.MultipartFile;

@Getter
@Setter
public class ChatMessageForm {
  private Long conversationId;
  private Long retryMessageId;

  @Size(max = 1200, message = "{validation.assistant.questionMax}")
  private String message;

  private List<MultipartFile> attachments = new ArrayList<>();
}
