package edu.myhug.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import edu.myhug.academic.service.SchoolQuestionPolicy;
import edu.myhug.web.SessionUser;
import java.util.List;
import org.junit.jupiter.api.Test;

class SchoolAssistantTest {
  private final GeminiAssistantClient gemini = mock(GeminiAssistantClient.class);
  private final SessionUser user = new SessionUser(1L, "student", "Sinh viên Demo", "STUDENT", "cs1");
  private final AssistantService service = new AssistantService(gemini, new SchoolQuestionPolicy());

  @Test
  void sendsProgressQuestionsToGeminiWithoutReadingMyHugRecords() {
    String question = "YC-12 đã xong chưa?";
    when(gemini.streamSynthesis(eq(question), eq(List.of()), eq(""), any()))
        .thenReturn("Bạn có thể xem tiến độ trong mục Yêu cầu liên hệ.");

    var answer = service.respond(question, List.of(), user, ignored -> {});

    assertEquals("GEMINI", answer.provider());
    assertEquals("Bạn có thể xem tiến độ trong mục Yêu cầu liên hệ.", answer.text());
    assertTrue(answer.links().isEmpty());
  }

  @Test
  void keepsEarlierQuestionsAndExcludesOldPrivateAnswers() {
    var earlier = new GeminiAssistantClient.Turn("user", "Mình muốn xin lại thẻ sinh viên.");
    var privateAnswer = new GeminiAssistantClient.Turn("model", "HS-22 đã được duyệt.");
    String question = "B hiểu tui hỏi gì hông?";
    when(gemini.streamSynthesis(eq(question), eq(List.of(earlier)), eq(""), any()))
        .thenReturn("Mình hiểu là bạn muốn xin lại thẻ sinh viên.");

    var answer = service.respond(question, List.of(earlier, privateAnswer), user, ignored -> {});

    assertEquals("Mình hiểu là bạn muốn xin lại thẻ sinh viên.", answer.text());
  }

  @Test
  void reportsGeminiUnavailableWithoutSendingACannedReply() {
    when(gemini.streamSynthesis(anyString(), anyList(), eq(""), any()))
        .thenThrow(new AssistantUnavailableException("DISABLED"));

    var error = assertThrows(AssistantUnavailableException.class,
        () -> service.respond("B là ai z?", List.of(), user, ignored -> {}));

    assertEquals("DISABLED", error.code());
  }
}
