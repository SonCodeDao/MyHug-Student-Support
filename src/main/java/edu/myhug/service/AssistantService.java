package edu.myhug.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import edu.myhug.academic.service.*;
import edu.myhug.domain.KnowledgeArticle;
import edu.myhug.repository.KnowledgeArticleRepository;
import edu.myhug.web.SessionUser;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;
import java.util.function.Consumer;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class AssistantService {
    private final KnowledgeArticleRepository articles;
    private final GeminiAssistantClient gemini;
    private final SchoolQuestionPolicy policy;
    private final AcademicReadService academics;
    private final ObjectMapper mapper;
    private final edu.myhug.campus.service.SchoolInformationReadService school;
    private final StudentSupportReadService support;
    private final AcademicRegistrationService registrations;
    private final StudentAccountReadService studentAccount;
    private static final Set<SchoolQuestionPolicy.Intent> READS =
            Set.of(
                    SchoolQuestionPolicy.Intent.GRADES,
                    SchoolQuestionPolicy.Intent.GPA,
                    SchoolQuestionPolicy.Intent.ATTENDANCE,
                    SchoolQuestionPolicy.Intent.SCHEDULE,
                    SchoolQuestionPolicy.Intent.FEES,
                    SchoolQuestionPolicy.Intent.PROGRAMS,
                    SchoolQuestionPolicy.Intent.REGISTRATION,
                    SchoolQuestionPolicy.Intent.COURSE_CHANGES,
                    SchoolQuestionPolicy.Intent.CALCULATOR,
                    SchoolQuestionPolicy.Intent.EVENTS,
                    SchoolQuestionPolicy.Intent.NEWS,
                    SchoolQuestionPolicy.Intent.RESOURCES,
                    SchoolQuestionPolicy.Intent.MAP,
                    SchoolQuestionPolicy.Intent.ROADMAP,
                    SchoolQuestionPolicy.Intent.APPLICATIONS,
                    SchoolQuestionPolicy.Intent.PROCEDURES);
    private static final Set<SchoolQuestionPolicy.Intent> PUBLIC_READS =
            Set.of(
                    SchoolQuestionPolicy.Intent.EVENTS,
                    SchoolQuestionPolicy.Intent.NEWS,
                    SchoolQuestionPolicy.Intent.RESOURCES,
                    SchoolQuestionPolicy.Intent.MAP,
                    SchoolQuestionPolicy.Intent.ROADMAP);
    private static final Set<String> MODES =
            Set.of("ACADEMIC", "KNOWLEDGE", "ADVICE", "CONVERSATION", "CLARIFY", "REFUSE");
    private static final Set<String> STOP =
            Set.of(
                    "cho", "cua", "minh", "toi", "can", "nao", "giup", "voi", "ban", "tui", "khong",
                    "duoc", "sao", "vay", "xin", "chao", "sinh", "vien", "truong", "myhug", "nhung",
                    "mot", "cac", "dang", "muon", "bao", "nhieu", "about", "what", "how", "the",
                    "and", "school");

    public Answer respond(
            String question,
            List<GeminiAssistantClient.Turn> history,
            SessionUser user,
            Consumer<String> delta) {
        return respond(question, history, user, List.of(), delta);
    }

    public Answer respond(
            String question,
            List<GeminiAssistantClient.Turn> history,
            SessionUser user,
            List<GeminiAssistantClient.Attachment> attachments,
            Consumer<String> delta) {
        var boundary = policy.boundary(question);
        if (boundary.isPresent())
            return send(new Answer(boundary.get(), List.of(), false, "POLICY"), delta);
        if (isIdentityQuestion(question)) {
            String identity =
                    gemini.isConfigured()
                            ? "Mình là trợ lý sinh viên MyHug (MHUT), dùng Google Gemini để hiểu"
                                    + " câu hỏi."
                            : "Mình là trợ lý sinh viên MyHug (MHUT).";
            return send(
                    new Answer(
                            identity
                                    + " Bạn có thể hỏi về lịch học, điểm, thủ tục, học liệu hoặc"
                                    + " đường đến phòng học.",
                            List.of(),
                            false,
                            "LOCAL"),
                    delta);
        }
        if (policy.containsPersonalIdentifier(question)) {
            var own = academics.profile(user).getStudentCode();
            var ids = Pattern.compile("(?i)\\b(?:SV|MH)\\d{6,12}\\b").matcher(question);
            while (ids.find())
                if (!ids.group().equalsIgnoreCase(own))
                    return send(
                            new Answer(
                                    "Mình chỉ mở được học vụ của tài khoản bạn đang đăng nhập. Bạn"
                                            + " muốn xem điểm, lịch học hay học phí của mình?",
                                    List.of(),
                                    false,
                                    "POLICY"),
                            delta);
        }
        var published =
                articles.findByStatusOrderByTopicAscTitleAsc("PUBLISHED").stream()
                        .filter(a -> a.getSlug() != null && a.getSlug().startsWith("myhug-"))
                        .filter(
                                a ->
                                        a.getEffectiveFrom() != null
                                                && !a.getEffectiveFrom().isAfter(LocalDate.now())
                                                && (a.getEffectiveTo() == null
                                                        || !a.getEffectiveTo()
                                                                .isBefore(LocalDate.now())))
                        .collect(
                                java.util.stream.Collectors.toMap(
                                        KnowledgeArticle::getSlug,
                                        a -> a,
                                        (a, b) -> a.getVersionNo() >= b.getVersionNo() ? a : b,
                                        LinkedHashMap::new))
                        .values()
                        .stream()
                        .toList();
        var context =
                policy.routingHistory(history).stream()
                        .map(
                                t ->
                                        new GeminiAssistantClient.Turn(
                                                t.role(), publicText(t.text(), user)))
                        .toList();
        String previous =
                context.stream()
                        .filter(t -> t.role().equals("user"))
                        .map(GeminiAssistantClient.Turn::text)
                        .collect(java.util.stream.Collectors.joining(" "));
        var sources = retrieve(published, question, previous);
        if (!gemini.isConfigured()) {
            if (attachments != null && !attachments.isEmpty())
                return send(
                        new Answer(
                                "Tệp đã được lưu trong hội thoại. Gemini hiện chưa bật nên mình"
                                    + " chưa thể đọc nội dung tệp; bạn có thể gửi lại khi kết nối"
                                    + " Gemini hoạt động.",
                                List.of(),
                                true,
                                "LOCAL"),
                        delta);
            return send(offline(question, history, user, sources), delta);
        }

        // Gemini interprets the request, never receives a connection or private database result.
        String modelQuestion =
                (question.isBlank() && attachments != null && !attachments.isEmpty()
                                ? "Bạn hãy xem và giải thích nội dung tệp đính kèm cho mình."
                                : publicText(question, user))
                        + (user != null && user.campusId() != null
                                ? "\n\nBối cảnh phiên từ máy chủ: cơ sở mặc định của người dùng là "
                                        + user.campusId()
                                        + ". Chỉ dùng mặc định này khi người dùng hỏi cơ sở của"
                                        + " mình; không tự thay đổi cơ sở được nêu rõ."
                                : "");
        String raw;
        try {
            raw = stream(modelQuestion, sources, context, attachments, ignored -> {});
        } catch (AssistantUnavailableException error) {
            if (!"PROVIDER".equals(error.code())) throw error;
            // The structured plan is still buffered: no partial answer or action has reached the
            // user.
            raw = stream(modelQuestion, sources, context, attachments, ignored -> {});
        }
        Plan plan;
        try {
            plan = plan(mapper.readTree(raw), sources);
        } catch (Exception invalid) {
            return send(
                    new Answer(
                            "Mình chưa đọc được phản hồi đầy đủ từ Gemini. Bạn thử gửi lại câu hỏi"
                                    + " nhé; dữ liệu của bạn vẫn được giữ nguyên.",
                            List.of(),
                            true,
                            "LOCAL"),
                    delta);
        }
        if (!plan.actions().isEmpty()) {
            var sections = new ArrayList<String>();
            var links = new ArrayList<ChatService.Source>();
            var actualSources = new LinkedHashMap<Long, KnowledgeArticle>();
            if (plan.mode().equals("KNOWLEDGE"))
                plan.sources().forEach(a -> actualSources.put(a.getArticleId(), a));
            boolean privateData = false;
            for (var read : plan.actions()) {
                // The account is always taken from the authenticated session, never from model
                // output.
                if (read.intent() == SchoolQuestionPolicy.Intent.APPLICATIONS
                        || read.intent() == SchoolQuestionPolicy.Intent.PROCEDURES) {
                    var reply = support.answer(read.intent(), user, read.query());
                    sections.add(reply.text());
                    links.addAll(reply.links());
                    if (read.intent() == SchoolQuestionPolicy.Intent.APPLICATIONS)
                        privateData = true;
                } else if (StudentAccountReadService.INTENTS.contains(read.intent())) {
                    var reply = studentAccount.answer(read.intent(), user, read.query());
                    sections.add(reply.text());
                    links.addAll(reply.links());
                    privateData = true;
                } else if (PUBLIC_READS.contains(read.intent())) {
                    var reply = school.answer(read.intent(), user, read.query());
                    sections.add(reply.text());
                    links.addAll(reply.links());
                    reply.sources().forEach(a -> actualSources.put(a.getArticleId(), a));
                } else if (read.intent() == SchoolQuestionPolicy.Intent.REGISTRATION
                        || read.intent() == SchoolQuestionPolicy.Intent.COURSE_CHANGES) {
                    sections.add(registrations.assistantAnswer(read.intent(), user));
                    links.add(
                            new ChatService.Source(
                                    "Mở đăng ký tín chỉ & đổi lớp",
                                    "/student/academics?view=registration"));
                    privateData = true;
                } else {
                    sections.add(
                            academics.answer(read.intent(), user, academicQuery(read, question)));
                    privateData = true;
                }
            }
            if ((plan.mode().equals("KNOWLEDGE") && plan.supported() && !plan.sources().isEmpty())
                    || (attachments != null && !attachments.isEmpty() && !plan.answer().isBlank()))
                sections.add(plan.answer());
            String retrievedData = String.join("\n\n", sections);
            try {
                String composed =
                        gemini.streamSynthesis(
                                publicText(question, user), context, retrievedData, ignored -> {});
                if (composed != null && !composed.isBlank() && !policy.unsafeOutput(composed))
                    return send(
                            new Answer(
                                    composed,
                                    List.copyOf(actualSources.values()),
                                    false,
                                    privateData ? "GEMINI_ACADEMIC" : "GEMINI",
                                    List.copyOf(links)),
                            delta);
            } catch (AssistantUnavailableException unavailable) {
                // Keep useful, account-scoped server results available when the writing pass fails.
            }
            return send(
                    new Answer(
                            retrievedData,
                            List.copyOf(actualSources.values()),
                            false,
                            privateData ? "GEMINI_ACADEMIC" : "GEMINI",
                            List.copyOf(links)),
                    delta);
        }
        if (plan.mode().equals("KNOWLEDGE") && (!plan.supported() || plan.sources().isEmpty()))
            return send(
                    new Answer(
                            plan.answer().isBlank()
                                    ? "Mình chưa có nguồn xác nhận chi tiết đó. Bạn cho mình biết"
                                            + " rõ tên thủ tục hoặc vấn đề đang gặp nhé?"
                                    : plan.answer(),
                            List.of(),
                            true,
                            "GEMINI"),
                    delta);
        return send(
                new Answer(plan.answer(), plan.sources(), plan.mode().equals("CLARIFY"), "GEMINI"),
                delta);
    }

    private String stream(
            String question,
            List<KnowledgeArticle> sources,
            List<GeminiAssistantClient.Turn> context,
            List<GeminiAssistantClient.Attachment> attachments,
            Consumer<String> output) {
        if (attachments == null || attachments.isEmpty())
            return gemini.streamAnswer(question, sources, context, output);
        return gemini.streamAnswer(question, sources, context, attachments, output);
    }

    private static boolean isIdentityQuestion(String question) {
        String text =
                SchoolQuestionPolicy.normalize(question)
                        .replaceAll("[\\p{P}]+$", "")
                        .stripTrailing();
        return text.matches(
                "(?:(?:b|ban|bot|tro ly|may|m) la ai(?: (?:v|z|vay|a|ha|da|the))?|who are you)");
    }

    private static String academicQuery(Read read, String originalQuestion) {
        if (read.intent() != SchoolQuestionPolicy.Intent.GRADES) return read.query();
        var comparison = SchoolQuestionPolicy.gradeComparison(originalQuestion);
        return switch (comparison) {
            case HIGHEST -> read.query() + " · điểm cao nhất";
            case LOWEST -> read.query() + " · điểm thấp nhất";
            case BOTH -> read.query() + " · điểm cao nhất và thấp nhất";
            case NONE -> read.query();
        };
    }

    private Plan plan(JsonNode result, List<KnowledgeArticle> sources) {
        if (!result.path("mode").isTextual()
                || !MODES.contains(result.path("mode").asText())
                || !result.path("actions").isArray()
                || !result.path("answer").isTextual()
                || !result.path("sourceIds").isArray()
                || !result.path("supported").isBoolean())
            throw new IllegalArgumentException("Incomplete assistant plan");
        String mode = result.path("mode").asText(), answer = result.path("answer").asText().trim();
        var actions = new LinkedHashSet<Read>();
        for (var node : result.path("actions")) {
            if (!node.path("intent").isTextual() || !node.path("query").isTextual())
                throw new IllegalArgumentException("Invalid read action");
            var intent = SchoolQuestionPolicy.Intent.valueOf(node.path("intent").asText());
            String query = node.path("query").asText().trim();
            if (!(READS.contains(intent) || StudentAccountReadService.INTENTS.contains(intent))
                    || query.isBlank()
                    || query.length() > 1200
                    || policy.boundary(query).isPresent())
                throw new IllegalArgumentException("Action is not a valid read");
            actions.add(new Read(intent, query));
        }
        if (actions.size() > 8 || answer.length() > 5000 || policy.unsafeOutput(answer))
            throw new IllegalArgumentException("Invalid assistant output");
        if (!actions.isEmpty() && !Set.of("ACADEMIC", "KNOWLEDGE").contains(mode))
            throw new IllegalArgumentException("Invalid read request");
        if (mode.equals("ACADEMIC") && actions.isEmpty())
            throw new IllegalArgumentException("Missing read request");
        if (actions.isEmpty() && answer.isBlank())
            throw new IllegalArgumentException("Empty response");
        var allowed = new HashMap<Long, KnowledgeArticle>();
        sources.forEach(a -> allowed.put(a.getArticleId(), a));
        var cited = new LinkedHashMap<Long, KnowledgeArticle>();
        for (var id : result.path("sourceIds")) {
            if (!id.isIntegralNumber() || !allowed.containsKey(id.longValue()))
                throw new IllegalArgumentException("Unapproved citation");
            cited.put(id.longValue(), allowed.get(id.longValue()));
        }
        if (mode.equals("KNOWLEDGE") && result.path("supported").asBoolean() && cited.isEmpty())
            throw new IllegalArgumentException("Missing policy source");
        return new Plan(
                mode,
                List.copyOf(actions),
                answer,
                List.copyOf(cited.values()),
                result.path("supported").asBoolean());
    }

    private Answer offline(
            String question,
            List<GeminiAssistantClient.Turn> history,
            SessionUser user,
            List<KnowledgeArticle> sources) {
        var decision = policy.evaluate(question, history);
        var intent = decision.intent();
        if (StudentAccountReadService.INTENTS.contains(intent)) {
            var reply = studentAccount.answer(intent, user, question);
            return new Answer(reply.text(), reply.sources(), false, "ACADEMIC", reply.links());
        }
        if (intent == SchoolQuestionPolicy.Intent.APPLICATIONS
                || intent == SchoolQuestionPolicy.Intent.PROCEDURES) {
            var reply = support.answer(intent, user, question);
            return new Answer(reply.text(), reply.sources(), false, "ACADEMIC", reply.links());
        }
        if (PUBLIC_READS.contains(intent)) {
            var reply = school.answer(intent, user, question);
            return new Answer(reply.text(), reply.sources(), false, "LOCAL", reply.links());
        }
        if (decision.intent() == SchoolQuestionPolicy.Intent.REGISTRATION
                || decision.intent() == SchoolQuestionPolicy.Intent.COURSE_CHANGES)
            return new Answer(
                    registrations.assistantAnswer(decision.intent(), user),
                    List.of(),
                    false,
                    "ACADEMIC",
                    List.of(
                            new ChatService.Source(
                                    "Mở đăng ký tín chỉ & đổi lớp",
                                    "/student/academics?view=registration")));
        if (READS.contains(decision.intent()))
            return new Answer(
                    academics.answer(decision.intent(), user, question),
                    List.of(),
                    false,
                    "ACADEMIC");
        if (decision.intent() == SchoolQuestionPolicy.Intent.ADVICE)
            return new Answer(
                    "Câu hỏi này thuộc hỗ trợ học tập và đời sống sinh viên. Gemini hiện chưa được"
                        + " bật nên mình chưa thể phân tích tình huống cụ thể; bạn vẫn có thể mở"
                        + " mục Học vụ hoặc gửi yêu cầu hỗ trợ cho nhà trường.",
                    List.of(),
                    false,
                    "LOCAL");
        if (decision.intent() == SchoolQuestionPolicy.Intent.FAQ && !sources.isEmpty())
            return new Answer(sources.get(0).getBody(), List.of(sources.get(0)), false, "LOCAL");
        return new Answer(
                "Gemini hiện chưa được bật. Bạn vẫn có thể mở Học vụ để xem bảng điểm, lịch học và"
                        + " học phí, hoặc gửi Yêu cầu hỗ trợ cho nhà trường.",
                List.of(),
                true,
                "LOCAL");
    }

    private String publicText(String text, SessionUser user) {
        String safe = policy.publicQuestion(text);
        if (user != null && user.fullName() != null && !user.fullName().isBlank())
            safe = safe.replaceAll("(?iu)" + Pattern.quote(user.fullName()), "[sinh viên]");
        return safe;
    }

    private List<KnowledgeArticle> retrieve(
            List<KnowledgeArticle> published, String query, String previous) {
        var current = terms(query);
        var context = terms(previous);
        return published.stream()
                .map(a -> Map.entry(a, score(a, current) * 3 + score(a, context)))
                .filter(e -> e.getValue() > 0)
                .sorted(Map.Entry.<KnowledgeArticle, Integer>comparingByValue().reversed())
                .limit(3)
                .map(Map.Entry::getKey)
                .toList();
    }

    private List<String> terms(String query) {
        return Arrays.stream(
                        SchoolQuestionPolicy.normalize(query)
                                .replaceAll("\\broad ?map\\b", "ke hoach phat trien")
                                .replaceAll("\\bdownload\\b", "tai phan mem")
                                .replaceAll("\\bjs\\b", "javascript")
                                .split("[^a-z0-9]+"))
                .filter(w -> w.length() > 2 && !STOP.contains(w))
                .distinct()
                .toList();
    }

    private int score(KnowledgeArticle article, List<String> terms) {
        String
                title =
                        " "
                                + SchoolQuestionPolicy.normalize(
                                                article.getTitle()
                                                        + " "
                                                        + Objects.toString(article.getSlug(), ""))
                                        .replaceAll("[^a-z0-9]+", " ")
                                + " ",
                body =
                        " "
                                + SchoolQuestionPolicy.normalize(article.getBody())
                                        .replaceAll("[^a-z0-9]+", " ")
                                + " ";
        int score = 0;
        for (String word : terms) {
            if (title.contains(" " + word + " ")) score += 6;
            if (body.contains(" " + word + " ")) score++;
        }
        return score;
    }

    private Answer send(Answer answer, Consumer<String> delta) {
        delta.accept(answer.text());
        return answer;
    }

    public boolean isGeminiConfigured() {
        return gemini.isConfigured();
    }

    private record Read(SchoolQuestionPolicy.Intent intent, String query) {}

    private record Plan(
            String mode,
            List<Read> actions,
            String answer,
            List<KnowledgeArticle> sources,
            boolean supported) {}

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
