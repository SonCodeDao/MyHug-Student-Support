package edu.timeless.service;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import org.springframework.stereotype.Service;
import edu.timeless.domain.Message;
import edu.timeless.dto.ChatMessageForm;
import edu.timeless.web.SessionUser;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ChatService {
    private final ChatPersistenceService persistence;
    private final AssistantService assistant;
    private final Set<Long> active = ConcurrentHashMap.newKeySet();

    public Result send(ChatMessageForm form, SessionUser user, Consumer<ChatPersistenceService.Prepared> started, Consumer<String> delta) {
        if (!active.add(user.accountId())) throw new AssistantUnavailableException("IN_PROGRESS");
        try {
            var prepared = persistence.prepare(form, user);
            started.accept(prepared);
            var answer = assistant.respond(prepared.question(), prepared.history(), delta);
            var saved = persistence.finish(prepared.conversationId(), answer, user);
            return new Result(prepared.conversationId(), prepared.userMessageId(), saved.getMessageId(), answer.text(), answer.provider(), answer.sources().stream().map(a -> new Source(a.getTitle(), "/student/guides?q=" + java.net.URLEncoder.encode(a.getTitle(), java.nio.charset.StandardCharsets.UTF_8))).toList());
        } finally { active.remove(user.accountId()); }
    }
    public List<Message> history(Long id, SessionUser user) { return persistence.history(id, user); }
    public record Source(String title, String url) { }
    public record Result(Long conversationId, Long userMessageId, Long messageId, String text, String provider, List<Source> sources) { }
}
