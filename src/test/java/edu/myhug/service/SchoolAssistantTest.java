package edu.myhug.service;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.myhug.academic.service.*;
import edu.myhug.domain.KnowledgeArticle;
import edu.myhug.repository.KnowledgeArticleRepository;
import edu.myhug.web.SessionUser;
class SchoolAssistantTest {
    final KnowledgeArticleRepository repository=mock(KnowledgeArticleRepository.class);
    final GeminiAssistantClient gemini=mock(GeminiAssistantClient.class);
    final AcademicReadService academic=mock(AcademicReadService.class);
    final SessionUser user=new SessionUser(1L,"demo","Sinh viên Demo","STUDENT","cs1");
    final AssistantService service=new AssistantService(repository,gemini,new SchoolQuestionPolicy(),academic,new ObjectMapper());
    private void configure() {
        var a=new KnowledgeArticle();a.setArticleId(42L);a.setSlug("myhug-xac-nhan");a.setTitle("Xin giấy xác nhận sinh viên");a.setBody("Chuẩn bị thẻ sinh viên và đơn đề nghị xác nhận.");a.setEffectiveFrom(LocalDate.of(2026,9,1));
        when(repository.findByStatusOrderByTopicAscTitleAsc("PUBLISHED")).thenReturn(List.of(a));when(gemini.isConfigured()).thenReturn(true);
    }
    @Test void outsideScopeNeverCallsGoogleOrAcademicData() {
        assertEquals("POLICY",service.respond("Viết code Java OOP giúp mình",List.of(),user,s->{}).provider());verifyNoInteractions(gemini,academic,repository);
    }
    @Test void privateRecordsStayInternal() {
        when(academic.answer(SchoolQuestionPolicy.Intent.GRADES,user,"Bảng điểm của mình")).thenReturn("Bảng điểm riêng");
        assertEquals("ACADEMIC",service.respond("Bảng điểm của mình",List.of(),user,s->{}).provider());verifyNoInteractions(gemini,repository);
    }
    @Test void onlyValidatedResponseAndApprovedCitationsReachStudent() {
        configure();when(gemini.streamAnswer(anyString(),anyList(),anyList(),any())).thenAnswer(call->{
            ((java.util.function.Consumer<String>)call.getArgument(3)).accept("unvalidated text");
            return "{\"answer\":\"Chuẩn bị thẻ sinh viên và đơn đề nghị.\",\"sourceIds\":[42],\"supported\":true}";
        });
        var emitted=new ArrayList<String>();var answer=service.respond("Xin giấy xác nhận sinh viên",List.of(),user,emitted::add);
        assertEquals("GEMINI",answer.provider());assertEquals(42L,answer.sources().get(0).getArticleId());assertEquals(List.of(answer.text()),emitted);
    }
    @Test void inventedSourcesRoleChangesAndInvalidJsonFailClosed() {
        configure();for(String raw:List.of("{\"answer\":\"Nội dung bịa\",\"sourceIds\":[999],\"supported\":true}","{\"answer\":\"Tôi đã sửa điểm của bạn\",\"sourceIds\":[42],\"supported\":true}","not JSON")) {
            when(gemini.streamAnswer(anyString(),anyList(),anyList(),any())).thenReturn(raw);
            assertEquals("LOCAL",service.respond("Xin giấy xác nhận sinh viên",List.of(),user,s->{}).provider());
        }
    }
    @Test void timeoutIsExplicit() {
        configure();when(gemini.streamAnswer(anyString(),anyList(),anyList(),any())).thenThrow(new AssistantUnavailableException("TIMEOUT"));
        assertThrows(AssistantUnavailableException.class,()->service.respond("Xin giấy xác nhận sinh viên",List.of(),user,s->{}));
    }
}
