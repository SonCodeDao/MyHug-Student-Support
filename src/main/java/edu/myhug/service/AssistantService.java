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
    if (Set.of(Intent.GRADES, Intent.GPA, Intent.ATTENDANCE, Intent.FEES,
        Intent.REGISTRATION, Intent.COURSE_CHANGES, Intent.CALCULATOR).contains(localIntent)) {
      return scope();
    }
    boolean asksIfUnderstood = normalized.matches(
        ".*\\b(?:hieu|nghe)\\b.*\\b(?:(?:noi|hoi) (?:gi|khong|hong|ko|k)|y (?:tui|minh|toi))\\b.*");
    boolean asksIdentity = localIntent == Intent.ROLE || normalized.matches(
        "(?:(?:b|bn|ban|may|m|cau|myhug) )?(?:la ai|la gi)(?: (?:z|v|vay|the))?[?!.]*");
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
    // Use recent questions as context without forwarding private lookup results.
    if (gemini.isConfigured() && !normalized.isBlank()) {
      try {
        var context = policy.routingHistory(history).stream()
            .filter(turn -> "user".equals(turn.role())
                && !CASE_CODE.matcher(SchoolQuestionPolicy.normalize(turn.text())).find()
                && !APPLICATION_CODE.matcher(SchoolQuestionPolicy.normalize(turn.text())).find())
            .map(turn -> new GeminiAssistantClient.Turn("user", publicQuestion(turn.text(), user)))
            .toList();
        String currentQuestion = publicQuestion(question, user);
        if (asksIdentity) currentQuestion = "Bạn là ai vậy?";
        else if (asksIfUnderstood) currentQuestion = "Bạn hiểu mình vừa hỏi gì không? "
            + "Hãy nói lại điều bạn hiểu từ tin nhắn trước, hoặc hỏi mình phần bạn chưa rõ.";
        String raw = gemini.streamAnswer(currentQuestion, List.of(), context, ignored -> {});
        var plan = mapper.readTree(raw);
        var actions = plan.path("actions");
        String mode = plan.path("mode").asText();
        if (actions.isArray() && actions.isEmpty()
            && ("CONVERSATION".equals(mode) || "CLARIFY".equals(mode))) {
          String reply = plan.path("answer").asText().strip();
          if (!reply.isBlank() && reply.length() <= 1200 && !policy.unsafeOutput(reply)) {
            return new Answer(reply, List.of(), false, "GEMINI");
          }
        }
        if (actions.isArray() && actions.size() == 1) {
          var intent = Intent.valueOf(actions.get(0).path("intent").asText());
          if (SUPPORT_INTENTS.contains(intent)) return read(intent, question, user, "GEMINI_ACADEMIC");
        }
      } catch (AssistantUnavailableException | com.fasterxml.jackson.core.JsonProcessingException
          | IllegalArgumentException unavailable) {
        // A local support lookup is still available if the classifier fails.
      }
    }
    if (asksIdentity) {
      return new Answer("Mình là trợ lý MyHug của MHUT. Rất vui được trò chuyện với bạn.",
          List.of(), false, "LOCAL");
    }
    if (asksIfUnderstood) {
      return new Answer("Mình nghe bạn. Bạn muốn mình làm rõ ý nào?", List.of(), false, "LOCAL");
    }
    if (localIntent == Intent.GREETING) {
      return new Answer("Mình đây, chào bạn!", List.of(), false, "LOCAL");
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
    var fallback = new Answer(reply.text(), reply.sources(), false,
        intent == Intent.PROCEDURES ? "LOCAL" : provider, reply.links());
    if (intent != Intent.PROCEDURES || reply.text().contains("Chưa có thủ tục phù hợp")) return fallback;
    return converse(query, user, reply.text(), fallback);
  }

  private Answer converse(String question, SessionUser user, String publicData, Answer fallback) {
    if (!gemini.isConfigured()) return fallback;
    try {
      String generated = gemini.streamSynthesis(publicQuestion(question, user), List.of(),
          publicData, ignored -> {});
      if (generated != null && !generated.isBlank()) {
        return new Answer(generated.strip(), fallback.sources(), false, "GEMINI", fallback.links());
      }
    } catch (AssistantUnavailableException unavailable) {
      // The local guide still answers when Gemini is temporarily unavailable.
    }
    return fallback;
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
