package edu.myhug.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.myhug.academic.service.SchoolQuestionPolicy;
import edu.myhug.campus.service.SchoolInformationReadService;
import edu.myhug.campus.service.SchoolInformationReadService.Reply;
import edu.myhug.web.SessionUser;
import java.util.List;
import org.junit.jupiter.api.Test;

class SchoolAssistantTest {
  private final GeminiAssistantClient gemini = mock(GeminiAssistantClient.class);
  private final SessionUser user = new SessionUser(1L, "student", "Sinh viên Demo", "STUDENT", "cs1");
  private final StudentSupportReadService support = mock(StudentSupportReadService.class);
  private final AssistantService service = new AssistantService(gemini, new SchoolQuestionPolicy(),
      new ObjectMapper(), support, mock(StudentAccountReadService.class), mock(SchoolInformationReadService.class));

  @Test
  void letsGeminiSelectPendingApplicationsForTheAuthenticatedStudent() {
    String question = "tui còn hồ sơ gì chưa được trả kết quả z";
    when(gemini.streamAnswer(eq(question), eq(List.of()), eq(List.of()), any()))
        .thenReturn("""
            {"actions":[{"intent":"APPLICATIONS_PENDING","query":""}],"answer":""}
            """);
    when(support.pendingApplications(user, "")).thenReturn(new Reply("HS-4 đang chờ kết quả.", List.of()));

    var answer = service.respond(question, List.of(), user, ignored -> {});

    assertEquals("GEMINI_ACADEMIC", answer.provider());
    assertEquals("HS-4 đang chờ kết quả.", answer.text());
    verify(support).pendingApplications(user, "");
  }

  @Test
  void keepsEarlierQuestionsAndExcludesOldPrivateAnswers() {
    var earlier = new GeminiAssistantClient.Turn("user", "Mình muốn xin lại thẻ sinh viên.");
    var privateAnswer = new GeminiAssistantClient.Turn("model", "HS-22 đã được duyệt.");
    String question = "B hiểu tui hỏi gì hông?";
    when(gemini.streamAnswer(eq(question), eq(List.of()), eq(List.of(earlier)), any()))
        .thenReturn("""
            {"actions":[],"answer":"Mình hiểu là bạn muốn xin lại thẻ sinh viên."}
            """);

    var answer = service.respond(question, List.of(earlier, privateAnswer), user, ignored -> {});

    assertEquals("Mình hiểu là bạn muốn xin lại thẻ sinh viên.", answer.text());
  }

  @Test
  void reportsGeminiUnavailableWithoutSendingACannedReply() {
    when(gemini.streamAnswer(anyString(), anyList(), anyList(), any()))
        .thenThrow(new AssistantUnavailableException("DISABLED"));

    var error = assertThrows(AssistantUnavailableException.class,
        () -> service.respond("B là ai z?", List.of(), user, ignored -> {}));

    assertEquals("DISABLED", error.code());
  }
}
