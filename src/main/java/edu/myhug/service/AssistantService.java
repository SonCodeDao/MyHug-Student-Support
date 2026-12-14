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
    Answer answer = answer(question, history, user);
    delta.accept(answer.text());
    return answer;
  }

  private Answer answer(String question, List<GeminiAssistantClient.Turn> history, SessionUser user) {
    var boundary = policy.boundary(question);
    if (boundary.isPresent()) return new Answer(boundary.get(), List.of(), false, "POLICY");
    String normalized = SchoolQuestionPolicy.normalize(question);
    if (CASE_CODE.matcher(normalized).find()) return read(Intent.ENQUIRIES, question, user, "ACADEMIC");
    if (APPLICATION_CODE.matcher(normalized).find()) {
      return read(Intent.APPLICATIONS, question, user, "ACADEMIC");
    }
    Intent localIntent = policy.evaluate(question, List.of()).intent();
    if (normalized.matches(".*\\b(?:hieu|nghe)\\b.*\\b(?:noi gi|noi khong|noi hong|noi ko|noi k)\\b.*")) {
      return social("Mình nghe bạn. Bạn muốn mình làm rõ ý nào? Nếu đang nói về một hồ sơ, "
          + "bạn có thể gửi mã HS hoặc YC để mình xem đúng hồ sơ.");
    }
    if (localIntent == Intent.ROLE || normalized.matches(
        "(?:(?:b|ban|may|m|cau|myhug) )?(?:la ai|la gi)(?: (?:z|v|vay|the))?[?!.]*")) {
      return role();
    }
    if (localIntent == Intent.GREETING) return greeting();
    if (normalized.matches("(?:(?:no|cai do|ho so do|yeu cau do) )?(?:den dau|toi dau|xong (?:chua|ch)|co ket qua chua)[?!.]*")) {
      for (int i = history.size() - 1; i >= Math.max(0, history.size() - 6); i--) {
        var turn = history.get(i);
        if (!"user".equals(turn.role()) || policy.boundary(turn.text()).isPresent()) continue;
        String earlier = SchoolQuestionPolicy.normalize(turn.text());
        var caseCode = CASE_CODE.matcher(earlier);
        var applicationCode = APPLICATION_CODE.matcher(earlier);
        boolean hasCase = caseCode.find();
        boolean hasApplication = applicationCode.find();
        if (!hasCase && !hasApplication) break;
        if (hasCase && !hasApplication) return read(Intent.ENQUIRIES, question + " " + caseCode.group(), user, "ACADEMIC");
        if (hasApplication && !hasCase) return read(Intent.APPLICATIONS, question + " " + applicationCode.group(), user, "ACADEMIC");
        break;
      }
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
          if (intent == Intent.ROLE) return role();
          if (intent == Intent.GREETING) return greeting();
        }
      } catch (AssistantUnavailableException | com.fasterxml.jackson.core.JsonProcessingException
          | IllegalArgumentException unavailable) {
        // A local support lookup is still available if the classifier fails.
      }
    }
    Intent intent = localIntent;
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

  private Answer role() {
    return social("Mình là trợ lý MyHug của MHUT. Bạn có thể hỏi mình cách làm thủ tục, "
        + "giấy tờ cần chuẩn bị hoặc tiến độ hồ sơ của bạn.");
  }

  private Answer greeting() {
    return social("Mình đây. Bạn cần tìm thủ tục hay xem hồ sơ nào?");
  }

  private Answer social(String message) {
    return new Answer(message, List.of(), false, "LOCAL");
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
