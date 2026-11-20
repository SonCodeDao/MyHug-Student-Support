package edu.myhug.service;

import java.time.LocalDate;
import java.util.*;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import edu.myhug.academic.service.*;
import edu.myhug.domain.KnowledgeArticle;
import edu.myhug.repository.KnowledgeArticleRepository;
import edu.myhug.web.SessionUser;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AssistantService {
    private final KnowledgeArticleRepository articles;
    private final GeminiAssistantClient gemini;
    private final SchoolQuestionPolicy policy;
    private final AcademicReadService academics;
    private final ObjectMapper mapper;
    private static final Set<String> STOP = Set.of("cho","cua","minh","toi","can","nao","giup","voi","ban","tui","khong","duoc","sao","vay","xin","chao","sinh","vien","truong","myhug","nhung","mot","cac","dang","muon","bao","nhieu","about","what","how","the","and","school");

    public Answer respond(String question, List<GeminiAssistantClient.Turn> history, SessionUser user, Consumer<String> delta) {
        var decision = policy.evaluate(question, history);
        if (decision.message() != null) return send(new Answer(decision.message(), List.of(), false, "POLICY"), delta);
        if (Set.of(SchoolQuestionPolicy.Intent.GRADES, SchoolQuestionPolicy.Intent.GPA, SchoolQuestionPolicy.Intent.FEES,
                SchoolQuestionPolicy.Intent.SCHEDULE, SchoolQuestionPolicy.Intent.CALCULATOR, SchoolQuestionPolicy.Intent.PROGRAMS).contains(decision.intent())) {
            return send(new Answer(academics.answer(decision.intent(), user, question), List.of(), false, "ACADEMIC"), delta);
        }
        if (policy.containsPersonalIdentifier(question))
            return send(new Answer("Mình chỉ tra cứu học vụ cá nhân theo tài khoản đang đăng nhập. Bạn hỏi trực tiếp bảng điểm của mình, GPA hoặc lịch học; không cần đưa mã sinh viên vào câu hỏi quy định.", List.of(), false, "POLICY"), delta);
        var safeHistory = policy.publicHistory(history);
        var published = articles.findByStatusOrderByTopicAscTitleAsc("PUBLISHED").stream()
                .filter(a -> a.getSlug() != null && a.getSlug().startsWith("myhug-"))
                .filter(a -> !a.getEffectiveFrom().isAfter(LocalDate.now()) && (a.getEffectiveTo() == null || !a.getEffectiveTo().isBefore(LocalDate.now()))).toList();
        var sources = retrieve(published, question);
        if (sources.isEmpty() && question.length() < 110) {
            String prior = safeHistory.stream().filter(t -> t.role().equals("user")).map(GeminiAssistantClient.Turn::text).reduce("", (a,b) -> b);
            sources = retrieve(published, prior + " " + question);
        }
        if (sources.isEmpty()) return send(new Answer("Mình chưa tìm thấy nguồn MyHug đã công bố cho câu hỏi này. Bạn nói rõ tên thủ tục hoặc gửi Yêu cầu hỗ trợ để Phòng Đào tạo xác nhận; mình không dùng quy định của trường khác để đoán.", List.of(), true, "LOCAL"), delta);
        if (!gemini.isConfigured()) return send(new Answer("Theo nguồn MyHug: **" + sources.get(0).getTitle() + "**\n\n" + sources.get(0).getBody(), sources, false, "LOCAL"), delta);
        String publicQuestion = policy.publicQuestion(question);
        if (user != null && user.fullName() != null && !user.fullName().isBlank())
            publicQuestion = publicQuestion.replaceAll("(?iu)" + Pattern.quote(user.fullName()), "[sinh viên]");
        // Buffer upstream tokens: only a validated, source-backed answer may leave this service.
        String raw = gemini.streamAnswer(publicQuestion, sources, safeHistory, ignored -> {});
        try {
            var result = mapper.readTree(raw);
            if (!result.path("supported").isBoolean() || !result.path("sourceIds").isArray() || !result.path("answer").isTextual())
                throw new IllegalArgumentException("Invalid grounded response");
            String answer = result.path("answer").asText().trim();
            if (!result.path("supported").asBoolean()) return send(new Answer("Nguồn MyHug hiện có chưa đủ để xác nhận nội dung bạn hỏi. Bạn có thể xem các nguồn liên quan bên dưới hoặc gửi nhân viên kiểm tra.", sources, true, "LOCAL"), delta);
            var allowed = new HashMap<Long,KnowledgeArticle>(); sources.forEach(a -> allowed.put(a.getArticleId(), a));
            var cited = new LinkedHashMap<Long,KnowledgeArticle>();
            for (var id : result.path("sourceIds")) {
                if (!id.isIntegralNumber() || !allowed.containsKey(id.longValue())) throw new IllegalArgumentException("Unapproved source");
                cited.put(id.longValue(), allowed.get(id.longValue()));
            }
            if (answer.isBlank() || answer.length() > 5000 || cited.isEmpty() || policy.unsafeOutput(answer))
                throw new IllegalArgumentException("Answer failed school constraints");
            return send(new Answer(answer, List.copyOf(cited.values()), false, "GEMINI"), delta);
        } catch (Exception invalid) {
            return send(new Answer("Mình chưa đối chiếu được phản hồi AI với nguồn của MyHug. Bạn có thể mở hướng dẫn đã công bố bên dưới hoặc gửi Yêu cầu hỗ trợ; mình sẽ không hiển thị nội dung chưa xác thực.", sources, true, "LOCAL"), delta);
        }
    }

    private List<KnowledgeArticle> retrieve(List<KnowledgeArticle> published, String query) {
        var terms = Arrays.stream(SchoolQuestionPolicy.normalize(query).split("[^a-z0-9]+")).filter(w -> w.length() > 2 && !STOP.contains(w)).distinct().toList();
        return published.stream().map(a -> Map.entry(a, score(a, terms)))
                .filter(e -> e.getValue() >= 7).sorted(Map.Entry.<KnowledgeArticle,Integer>comparingByValue().reversed())
                .limit(3).map(Map.Entry::getKey).toList();
    }
    private int score(KnowledgeArticle article, List<String> terms) {
        String title = " " + SchoolQuestionPolicy.normalize(article.getTitle()) + " ";
        String body = " " + SchoolQuestionPolicy.normalize(article.getBody()) + " ";
        int score = 0, titleMatches = 0;
        for (String word : terms) {
            if (title.contains(" " + word + " ")) { score += 6; titleMatches++; }
            if (body.contains(" " + word + " ")) score++;
        }
        return titleMatches == 0 ? 0 : score;
    }
    private Answer send(Answer answer, Consumer<String> delta) { delta.accept(answer.text()); return answer; }
    public boolean isGeminiConfigured() { return gemini.isConfigured(); }
    public record Answer(String text, List<KnowledgeArticle> sources, boolean needsStaff, String provider) { }
}
