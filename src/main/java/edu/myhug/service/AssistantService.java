package edu.myhug.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.myhug.academic.service.SchoolQuestionPolicy;
import edu.myhug.academic.service.SchoolQuestionPolicy.Intent;
import edu.myhug.domain.KnowledgeArticle;
import edu.myhug.web.SessionUser;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AssistantService {
  private static final Set<Intent> SUPPORT_INTENTS =
      Set.of(Intent.PROCEDURES, Intent.APPLICATIONS, Intent.ENQUIRIES);
  private static final Pattern CASE_CODE =
      Pattern.compile("\\b(?:yc-[0-9]{1,18}|mh-demo-case-[0-9]+|mh-[0-9]+-[a-z0-9-]+)\\b");
  private static final Pattern APPLICATION_CODE =
      Pattern.compile("\\b(?:hs|mh-demo-hs)-[a-z0-9-]+\\b");
  private final GeminiAssistantClient gemini;
  private final SchoolQuestionPolicy policy;
  private final ObjectMapper mapper;
  private final StudentSupportReadService support;
  private final StudentAccountReadService studentAccount;

  public Answer respond(
      String question, List<GeminiAssistantClient.Turn> history, SessionUser user,
      Consumer<String> delta) {
    return respond(question, history, user, List.of(), delta);
  }

  public Answer respond(
      String question, List<GeminiAssistantClient.Turn> history, SessionUser user,
      List<GeminiAssistantClient.Attachment> attachments, Consumer<String> delta) {
    Answer answer = answer(question, user);
    delta.accept(answer.text());
    return answer;
  }

  private Answer answer(String question, SessionUser user) {
    var boundary = policy.boundary(question);
    if (boundary.isPresent()) return new Answer(boundary.get(), List.of(), false, "POLICY");
    String normalized = SchoolQuestionPolicy.normalize(question);
    if (CASE_CODE.matcher(normalized).find()) return read(Intent.ENQUIRIES, question, user, "ACADEMIC");
    if (APPLICATION_CODE.matcher(normalized).find()) {
      return read(Intent.APPLICATIONS, question, user, "ACADEMIC");
    }
    // Gemini reads only the current question. The portal performs the scoped lookup locally.
    if (gemini.isConfigured() && !normalized.isBlank()) {
      try {
        String raw = gemini.streamAnswer(
            publicQuestion(question, user), List.of(), List.of(), ignored -> {});
        var actions = mapper.readTree(raw).path("actions");
        if (actions.isArray() && actions.size() == 1) {
          var intent = Intent.valueOf(actions.get(0).path("intent").asText());
          if (SUPPORT_INTENTS.contains(intent)) return read(intent, question, user, "GEMINI_ACADEMIC");
        }
        return scope();
      } catch (AssistantUnavailableException | com.fasterxml.jackson.core.JsonProcessingException
          | IllegalArgumentException unavailable) {
        // A local support lookup is still available if the classifier fails.
      }
    }
    Intent intent = policy.evaluate(question, List.of()).intent();
    if (intent == Intent.APPLICATIONS || intent == Intent.ENQUIRIES) {
      return read(intent, question, user, "ACADEMIC");
    }
    if (normalized.matches(".*(?:thu tuc|giay xac nhan|cap lai the|giay to|ho so can|gia han dong|phuc khao|bao luu).*")) {
      return read(Intent.PROCEDURES, question, user, "LOCAL");
    }
    return scope();
  }

  private String publicQuestion(String question, SessionUser user) {
    String safe = policy.publicQuestion(question);
    if (user != null && user.fullName() != null && !user.fullName().isBlank()) {
      safe = safe.replaceAll("(?iu)" + Pattern.quote(user.fullName()), "[sinh viên]");
    }
    return safe;
  }

  private Answer read(Intent intent, String query, SessionUser user, String provider) {
    var reply = intent == Intent.ENQUIRIES
        ? studentAccount.answer(intent, user, query)
        : support.answer(intent, user, query);
    return new Answer(reply.text(), reply.sources(), false, provider, reply.links());
  }

  private Answer scope() {
    return new Answer(
        "Mình hỗ trợ tìm thủ tục, chuẩn bị giấy tờ và xem tiến độ hồ sơ hoặc yêu cầu của bạn."
            + " Bạn muốn mở thủ tục nào hoặc có mã HS / YC cần tra cứu không?",
        List.of(), false, "LOCAL",
        List.of(
            new ChatService.Source("Thủ tục trực tuyến", "/student/procedures"),
            new ChatService.Source("Yêu cầu của tôi", "/student/enquiries")));
  }

  public boolean isGeminiConfigured() {
    return gemini.isConfigured();
  }

  public record Answer(
      String text,
      List<KnowledgeArticle> sources,
      boolean needsStaff,
      String provider,
      List<ChatService.Source> links) {
    public Answer(
        String text, List<KnowledgeArticle> sources, boolean needsStaff, String provider) {
      this(text, sources, needsStaff, provider, List.of());
    }
  }
}
