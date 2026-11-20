package edu.timeless.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import java.util.*;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import edu.timeless.domain.KnowledgeArticle;
import edu.timeless.repository.KnowledgeArticleRepository;

class AssistantServiceTest {
    @Test void usesLocalGuidanceOnlyWhenTheIntegrationIsDisabled() {
        var repository = mock(KnowledgeArticleRepository.class); var gemini = mock(GeminiAssistantClient.class);
        var article = article();
        when(repository.findByStatusOrderByTopicAscTitleAsc("PUBLISHED")).thenReturn(List.of(article));
        var answer = new AssistantService(repository, gemini).respond("Cần giấy xác nhận sinh viên gồm hồ sơ gì?");
        assertTrue(answer.text().contains("thẻ sinh viên"));
        assertEquals("SIMULATED", answer.provider());
        verify(gemini, never()).streamAnswer(anyString(),anyList(),anyList(),any());
    }
    @Test void anEnabledProviderFailureIsNotReplacedWithAnUnrelatedArticle() {
        var repository = mock(KnowledgeArticleRepository.class); var gemini = mock(GeminiAssistantClient.class);
        when(repository.findByStatusOrderByTopicAscTitleAsc("PUBLISHED")).thenReturn(List.of(article()));
        when(gemini.isConfigured()).thenReturn(true);
        when(gemini.streamAnswer(anyString(),anyList(),anyList(),any())).thenThrow(new AssistantUnavailableException("TIMEOUT"));
        assertThrows(AssistantUnavailableException.class, () -> new AssistantService(repository, gemini).respond("xin giấy xác nhận sinh viên"));
    }
    @Test void followUpIncludesPriorTopicAndConversationContext() {
        var repository = mock(KnowledgeArticleRepository.class); var gemini = mock(GeminiAssistantClient.class);
        var article = article(); when(repository.findByStatusOrderByTopicAscTitleAsc("PUBLISHED")).thenReturn(List.of(article));
        when(gemini.isConfigured()).thenReturn(true);
        List<GeminiAssistantClient.Turn> history = List.of(new GeminiAssistantClient.Turn("user","Mình cần giấy xác nhận sinh viên"),new GeminiAssistantClient.Turn("model","Bạn dùng để làm gì?"));
        when(gemini.streamAnswer(eq("để thực tập đó"),eq(List.of(article)),eq(history),any())).thenReturn("Bạn chuẩn bị thẻ sinh viên và đơn đề nghị.");
        var answer = new AssistantService(repository, gemini).respond("để thực tập đó",history,ignored -> {});
        assertEquals("GEMINI",answer.provider()); assertTrue(answer.text().contains("đơn đề nghị"));
    }
    @Test void conversationalQuestionsStillReachTheModelWithoutMatchingArticles() {
        var repository = mock(KnowledgeArticleRepository.class); var gemini = mock(GeminiAssistantClient.class);
        when(repository.findByStatusOrderByTopicAscTitleAsc("PUBLISHED")).thenReturn(List.of());
        when(gemini.isConfigured()).thenReturn(true);
        when(gemini.streamAnswer(eq("b co hieu tui noi gi k"),eq(List.of()),eq(List.of()),any())).thenReturn("Mình hiểu, bạn đang hỏi mình có theo kịp ý bạn không.");
        var answer = new AssistantService(repository,gemini).respond("b co hieu tui noi gi k");
        assertEquals("GEMINI",answer.provider()); assertTrue(answer.text().contains("Mình hiểu"));
    }
    private KnowledgeArticle article() {
        var a = new KnowledgeArticle();a.setArticleId(1L);a.setTitle("Xin giấy xác nhận sinh viên");a.setTopic("Học vụ");a.setBody("Chuẩn bị thẻ sinh viên và đơn đề nghị xác nhận.");return a;
    }
    @Test void generalJavaStudyQuestionsDoNotAcquireUnrelatedSchoolProcedures() {
        var repository = mock(KnowledgeArticleRepository.class); var gemini = mock(GeminiAssistantClient.class);
        var fee = article(); fee.setTitle("Gia hạn đóng học phí");
        var leave = article(); leave.setTitle("Bảo lưu kết quả học tập");
        var appointment = article(); appointment.setTitle("Đặt lịch tư vấn lộ trình học tập");
        when(repository.findByStatusOrderByTopicAscTitleAsc("PUBLISHED")).thenReturn(List.of(fee, leave, appointment));
        when(gemini.isConfigured()).thenReturn(true);
        when(gemini.streamAnswer(anyString(), eq(List.of()), anyList(), any())).thenReturn("Bạn có thể luyện OOP qua một dự án Java nhỏ.");
        var answer = new AssistantService(repository, gemini).respond("Mình học Java và cần ôn OOP trong 3 ngày, gợi ý lịch học ngắn giúp mình.");
        assertEquals("GEMINI", answer.provider()); assertTrue(answer.sources().isEmpty());
    }
    @Test void equivalentGuideTitlesDoNotProduceDuplicateSourceLinks() {
        var repository = mock(KnowledgeArticleRepository.class); var gemini = mock(GeminiAssistantClient.class);
        var original = article(); var duplicate = article(); duplicate.setArticleId(2L); duplicate.setTitle("Giấy xác nhận sinh viên");
        when(repository.findByStatusOrderByTopicAscTitleAsc("PUBLISHED")).thenReturn(List.of(original, duplicate));
        when(gemini.isConfigured()).thenReturn(true);
        when(gemini.streamAnswer(anyString(), anyList(), anyList(), any())).thenReturn("Bạn chuẩn bị hồ sơ nhé.");
        var answer = new AssistantService(repository, gemini).respond("Mình cần giấy xác nhận sinh viên.");
        assertEquals(1, answer.sources().size());
    }
    @Test void changingTopicsDoesNotKeepUnrelatedGuidesFromThePreviousQuestion() {
        var repository = mock(KnowledgeArticleRepository.class); var gemini = mock(GeminiAssistantClient.class);
        when(repository.findByStatusOrderByTopicAscTitleAsc("PUBLISHED")).thenReturn(List.of(article()));
        when(gemini.isConfigured()).thenReturn(true);
        when(gemini.streamAnswer(anyString(), eq(List.of()), anyList(), any())).thenReturn("Bạn ôn OOP trong Java theo ba ngày nhé.");
        var history = List.of(new GeminiAssistantClient.Turn("user", "Mình cần giấy xác nhận sinh viên."));
        var answer = new AssistantService(repository, gemini).respond("Mình đang học Java và cần ôn OOP trong 3 ngày, gợi ý lịch học ngắn giúp mình.", history, ignored -> {});
        assertTrue(answer.sources().isEmpty()); assertEquals("GEMINI", answer.provider());
    }
}
