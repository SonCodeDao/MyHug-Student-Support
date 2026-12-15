package edu.myhug.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.myhug.academic.service.SchoolQuestionPolicy;
import edu.myhug.academic.service.SchoolQuestionPolicy.Intent;
import edu.myhug.campus.service.SchoolInformationReadService;
import edu.myhug.campus.service.SchoolInformationReadService.Reply;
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
  private final ObjectMapper mapper;
  private final StudentSupportReadService support;
  private final StudentAccountReadService account;
  private final SchoolInformationReadService school;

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
    var safeHistory = history.stream()
        .filter(turn -> "user".equals(turn.role()) || "public-model".equals(turn.role()))
        .toList();
    var context = policy.routingHistory(safeHistory).stream()
        .map(turn -> new GeminiAssistantClient.Turn(
            "user".equals(turn.role()) ? "user" : "model", publicQuestion(turn.text(), user)))
        .toList();
    String raw = gemini.streamAnswer(publicQuestion(question, user), List.of(), context, ignored -> {});
    try {
      var response = mapper.readTree(raw);
      var actions = response.path("actions");
      if (actions.isArray() && actions.size() == 1) {
        var action = actions.get(0);
        String query = action.path("query").asText();
        String intent = action.path("intent").asText();
        Reply result = switch (intent) {
          case "APPLICATIONS_PENDING" -> support.pendingApplications(user, query);
          case "APPLICATIONS" -> support.answer(Intent.APPLICATIONS, user, query);
          case "ENQUIRIES" -> account.answer(Intent.ENQUIRIES, user, query);
          case "PROCEDURES" -> support.answer(Intent.PROCEDURES, user, query);
          case "GUIDES" -> school.guide(query);
          case "NEWS", "EVENTS", "ROADMAP", "RESOURCES", "MAP" ->
              school.answer(Intent.valueOf(intent), user, query);
          default -> throw new AssistantUnavailableException("EMPTY");
        };
        if ("APPLICATIONS".equals(intent) || "APPLICATIONS_PENDING".equals(intent)
            || "ENQUIRIES".equals(intent)) {
          return new Answer(result.text(), result.sources(), false, "GEMINI_ACADEMIC", result.links());
        }
        return explainPublicInformation(question, context, user, result);
      }
      String answer = response.path("answer").asText().strip();
      if (actions.isArray() && actions.isEmpty() && !answer.isBlank() && !policy.unsafeOutput(answer)) {
        return new Answer(answer, List.of(), false, "GEMINI");
      }
    } catch (com.fasterxml.jackson.core.JsonProcessingException malformed) {
      throw new AssistantUnavailableException("EMPTY");
    }
    throw new AssistantUnavailableException("EMPTY");
  }

  private Answer explainPublicInformation(String question, List<GeminiAssistantClient.Turn> context,
      SessionUser user, Reply result) {
    try {
      String answer = gemini.streamSynthesis(publicQuestion(question, user), context, result.text(),
          ignored -> {});
      if (answer != null && !answer.isBlank() && !policy.unsafeOutput(answer)) {
        return new Answer(answer.strip(), result.sources(), false, "GEMINI", result.links());
      }
    } catch (AssistantUnavailableException unavailable) {
      // The published information is still available if Gemini cannot compose the response.
    }
    return new Answer(result.text(), result.sources(), false, "LOCAL", result.links());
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
