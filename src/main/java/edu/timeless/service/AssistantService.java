package edu.timeless.service;

import java.text.Normalizer;
import java.util.*;
import java.util.function.Consumer;
import org.springframework.stereotype.Service;
import edu.timeless.domain.KnowledgeArticle;
import edu.timeless.repository.KnowledgeArticleRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AssistantService {
    private final KnowledgeArticleRepository articles;
    private final GeminiAssistantClient gemini;
    private static final Set<String> STOP_WORDS = Set.of("cho","cua","minh","toi","can","the","nao","giup","voi","ban","tui","khong","hieu","noi","duoc","sao","vay","what","how","you","and","xin","chao");

    public Answer respond(String question) { return respond(question, List.of(), ignored -> {}); }

    public Answer respond(String question, List<GeminiAssistantClient.Turn> history, Consumer<String> delta) {
        String previousTopic = history.stream().filter(t -> t.role().equals("user"))
                .skip(Math.max(0, history.stream().filter(t -> t.role().equals("user")).count() - 2))
                .map(GeminiAssistantClient.Turn::text).reduce("", (a,b) -> a + " " + b);
        var published = articles.findByStatusOrderByTopicAscTitleAsc("PUBLISHED");
        List<KnowledgeArticle> sources = relevant(published, question);
        String normalized = normalize(question);
        boolean followUp = (terms(question).size() <= 2 || normalized.matches(".*\\b(nhac lai|y do|nhu tren|hieu|ho so|giay to|bao lau)\\b.*"))
                && !normalized.matches("^(xin chao|chao|hello|hi|cam on|thanks)\\b.*");
        if (sources.isEmpty() && followUp) sources = relevant(published, previousTopic + " " + question);
        if (gemini.isConfigured()) {
            String answer = gemini.streamAnswer(question, sources, history, delta);
            return new Answer(answer, sources, sources.isEmpty(), "GEMINI");
        }
        String answer = sources.isEmpty()
                ? "Trợ lý AI đang tắt. Bạn có thể mở kho hướng dẫn hoặc gửi câu hỏi cho nhân viên."
                : "Hướng dẫn cục bộ: " + sources.get(0).getBody();
        delta.accept(answer);
        return new Answer(answer, sources, sources.isEmpty(), "SIMULATED");
    }

    private List<KnowledgeArticle> relevant(List<KnowledgeArticle> published, String query) {
        List<String> terms = terms(query);
        Set<String> selectedTitles = new HashSet<>();
        return published.stream()
                .filter(a -> !a.getTitle().isBlank())
                .map(a -> new RankedArticle(a, score(a, terms, query)))
                .filter(a -> a.score() >= 4)
                .sorted(Comparator.comparingInt(RankedArticle::score).reversed()).limit(3)
                .map(RankedArticle::article)
                .filter(a -> selectedTitles.add(normalize(a.getTitle()).replaceFirst("^xin ", ""))).toList();
    }

    private int score(KnowledgeArticle article, List<String> terms, String query) {
        String title = normalize(article.getTitle()), body = normalize(article.getBody()), topic = normalize(article.getTopic());
        // Generic words such as "học" must not attach fee or leave-of-absence guides to a Java question.
        String[] words = normalize(query).split("[^a-z0-9]+");
        boolean related = false;
        for (int index = 0; index + 1 < words.length; index++) {
            String phrase = words[index] + " " + words[index + 1];
            if (phrase.length() >= 6 && !Set.of("sinh vien", "hoc tap", "huong dan", "cua ban", "nguoi dung").contains(phrase)
                    && (" " + title + " ").contains(" " + phrase + " ")) { related = true; break; }
        }
        if (!related) return 0;
        int score = 0;
        for (String term : terms) {
            if (title.contains(term)) score += 5;
            if (topic.contains(term)) score += 3;
            if (body.contains(term)) score++;
        }
        return score;
    }
    private List<String> terms(String input) {
        return Arrays.stream(normalize(input).split("[^a-z0-9]+")).filter(w -> w.length() > 2 && !STOP_WORDS.contains(w)).distinct().toList();
    }
    private String normalize(String text) {
        return Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFD).replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT).replace('đ','d');
    }
    public boolean isGeminiConfigured() { return gemini.isConfigured(); }
    public record Answer(String text, List<KnowledgeArticle> sources, boolean needsStaff, String provider) { }
    private record RankedArticle(KnowledgeArticle article, int score) { }
}
