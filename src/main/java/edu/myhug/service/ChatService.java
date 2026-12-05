package edu.myhug.service;

import edu.myhug.domain.Message;
import edu.myhug.dto.ChatMessageForm;
import edu.myhug.web.SessionUser;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

@Service
@RequiredArgsConstructor
public class ChatService {
    private final ChatPersistenceService persistence;
    private final AssistantService assistant;
    private final Set<Long> active = ConcurrentHashMap.newKeySet();

    public Result send(
            ChatMessageForm form,
            SessionUser user,
            Consumer<ChatPersistenceService.Prepared> started,
            Consumer<String> delta) {
        if (!active.add(user.accountId())) throw new AssistantUnavailableException("IN_PROGRESS");
        try {
            var prepared = persistence.prepare(form, user);
            started.accept(prepared);
            var answer =
                    assistant.respond(
                            prepared.question(),
                            prepared.history(),
                            user,
                            prepared.modelAttachments(),
                            delta);
            var saved = persistence.finish(prepared.conversationId(), answer, user);
            var sources = new ArrayList<>(ChatSourceLinks.forAnswer(answer));
            if (Set.of("ACADEMIC", "GEMINI_ACADEMIC").contains(answer.provider())
                    && sources.stream().noneMatch(s -> s.url().startsWith("/student/applications")))
                sources.add(new Source("Mở dữ liệu học vụ của tôi", "/student/academics"));
            return new Result(
                    prepared.conversationId(),
                    prepared.userMessageId(),
                    saved.getMessageId(),
                    answer.text(),
                    answer.provider(),
                    sources);
        } finally {
            active.remove(user.accountId());
        }
    }

    public List<Message> history(Long id, SessionUser user) {
        return persistence.history(id, user);
    }

    public record Source(String title, String url) {}

    public record Result(
            Long conversationId,
            Long userMessageId,
            Long messageId,
            String text,
            String provider,
            List<Source> sources) {}
}
