package edu.myhug.service;

import edu.myhug.academic.service.SchoolQuestionPolicy;
import edu.myhug.domain.KnowledgeArticle;
import edu.myhug.web.SessionUser;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AssistantService {
  private final GeminiAssistantClient gemini;
  private final SchoolQuestionPolicy policy;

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
    var context = policy.routingHistory(history).stream()
        .filter(turn -> "user".equals(turn.role()))
        .map(turn -> new GeminiAssistantClient.Turn("user", publicQuestion(turn.text(), user)))
        .toList();
    String answer = gemini.streamSynthesis(publicQuestion(question, user), context, "", ignored -> {});
    if (answer == null || answer.isBlank() || policy.unsafeOutput(answer)) {
      throw new AssistantUnavailableException("EMPTY");
    }
    return new Answer(answer.strip(), List.of(), false, "GEMINI");
  }

  private String publicQuestion(String question, SessionUser user) {
    String safe = policy.publicQuestion(question);
    if (user != null && user.fullName() != null && !user.fullName().isBlank()) {
      safe = safe.replaceAll("(?iu)" + Pattern.quote(user.fullName()), "[sinh viên]");
    }
    return safe;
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
