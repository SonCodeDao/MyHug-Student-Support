package edu.myhug.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.myhug.academic.service.SchoolQuestionPolicy;
import edu.myhug.academic.service.SchoolQuestionPolicy.Intent;
import edu.myhug.campus.service.SchoolInformationReadService.Reply;
import edu.myhug.web.SessionUser;
import java.util.List;
import org.junit.jupiter.api.Test;

class SchoolAssistantTest {
  private final GeminiAssistantClient gemini = mock(GeminiAssistantClient.class);
  private final StudentSupportReadService support = mock(StudentSupportReadService.class);
  private final StudentAccountReadService accountReads = mock(StudentAccountReadService.class);
  private final SessionUser user = new SessionUser(1L, "student", "Sinh viên Demo", "STUDENT", "cs1");
  private final AssistantService service = new AssistantService(
      gemini, new SchoolQuestionPolicy(), new ObjectMapper(), support, accountReads);

  @Test
  void geminiClassifiesProceduresAndCannotSupplyItsOwnAnswer() {
    classifyAs("PROCEDURES");
    String question = "Cho mình xin giấy giới thiệu thực tập";
    when(support.answer(Intent.PROCEDURES, user, question))
        .thenReturn(new Reply("Giấy giới thiệu thực tập", List.of()));
    var answer = service.respond(question, List.of(), user, ignored -> {});
    assertEquals("Giấy giới thiệu thực tập", answer.text());
    verify(gemini).streamAnswer(anyString(), eq(List.of()), eq(List.of()), any());
    verify(gemini, never()).streamSynthesis(anyString(), anyList(), anyString(), any());
  }

  @Test
  void scopeRejectsAnAcademicActionEvenIfProviderOffersAnAnswer() {
    classifyAs("GRADES");
    var answer = service.respond("GPA của mình là bao nhiêu?", List.of(), user, ignored -> {});
    assertEquals("LOCAL", answer.provider());
    assertFalse(answer.text().contains("Nội dung do Gemini tự tạo"));
    verifyNoInteractions(support, accountReads);
  }

  @Test
  void scopedLookupUsesOnlyTheSignedInStudentAndPreservesShortCode() {
    when(accountReads.answer(Intent.ENQUIRIES, user, "YC-12"))
        .thenReturn(new Reply("Chờ xác nhận bàn giao", List.of()));
    assertEquals("Chờ xác nhận bàn giao", service.respond("YC-12", List.of(), user, ignored -> {}).text());
    when(support.answer(Intent.APPLICATIONS, user, "HS-2"))
        .thenReturn(new Reply("Chờ duyệt hồ sơ", List.of()));
    assertEquals("Chờ duyệt hồ sơ", service.respond("HS-2", List.of(), user, ignored -> {}).text());
    verifyNoInteractions(gemini);
  }

  @Test
  void fallbackStillHelpsWithSupportedProcedures() {
    String question = "Xin giấy xác nhận sinh viên";
    when(support.answer(Intent.PROCEDURES, user, question))
        .thenReturn(new Reply("Mở thủ tục xác nhận sinh viên", List.of()));
    assertEquals(
        "Mở thủ tục xác nhận sinh viên",
        service.respond(question, List.of(), user, ignored -> {}).text());
  }

  @Test
  void fallbackDoesNotReadAcademicRecordsOrPassConversationHistory() {
    var answer = service.respond("Cho tui xem học phí còn nợ", List.of(), user, ignored -> {});
    assertTrue(answer.text().contains("chuẩn bị giấy tờ"));
    verifyNoInteractions(support, accountReads);
  }

  @Test
  void handlesColloquialQuestionsAboutTheAssistantDirectly() {
    assertTrue(service.respond("B LA AI Z", List.of(), user, ignored -> {}).text().contains("trợ lý MyHug"));
    assertTrue(service.respond("ỦA HIỂU TUI NÓI GÌ HÔNG", List.of(), user, ignored -> {})
        .text().contains("Mình nghe bạn"));
    verifyNoInteractions(gemini, support, accountReads);
  }

  @Test
  void progressFollowUpUsesTheRecentExplicitCodeLocally() {
    when(support.answer(Intent.APPLICATIONS, user, "tới đâu hs-2"))
        .thenReturn(new Reply("Đang chờ duyệt", List.of()));
    var history = List.of(new GeminiAssistantClient.Turn("user", "xem HS-2"),
        new GeminiAssistantClient.Turn("model", "Hồ sơ đang xử lý"));
    assertEquals("Đang chờ duyệt",
        service.respond("tới đâu", history, user, ignored -> {}).text());
    verifyNoInteractions(gemini);
  }

  private void classifyAs(String intent) {
    when(gemini.isConfigured()).thenReturn(true);
    when(gemini.streamAnswer(anyString(), anyList(), anyList(), any()))
        .thenReturn("""
            {"actions":[{"intent":"%s","query":"example"}],"answer":"Nội dung do Gemini tự tạo"}
            """.formatted(intent));
  }
}
