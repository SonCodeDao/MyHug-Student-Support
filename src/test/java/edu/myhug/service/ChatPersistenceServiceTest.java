package edu.myhug.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import edu.myhug.domain.*;
import edu.myhug.dto.ChatMessageForm;
import edu.myhug.repository.*;
import edu.myhug.web.SessionUser;

import org.junit.jupiter.api.Test;

import java.util.*;

class ChatPersistenceServiceTest {
    @Test
    void privateAcademicAnswersAreNeverSentBackToGoogleAsConversationHistory() {
        var f = new Fixture();
        var question = f.message(4L, "STUDENT", null, "điểm và ca học tiếp theo");
        var privateAnswer =
                f.message(5L, "ASSISTANT", "GEMINI_ACADEMIC", "PRIVATE_GRADE_AND_SCHEDULE");
        when(f.messages.findByConversation_ConversationIdOrderByCreatedAtAsc(10L))
                .thenReturn(List.of(question, privateAnswer));
        var form = new ChatMessageForm();
        form.setConversationId(10L);
        form.setMessage("bạn không có dữ liệu hả");
        var prepared = f.service.prepare(form, f.user);
        assertEquals(2, prepared.history().size());
        assertEquals(question.getBody(), prepared.history().get(0).text());
        assertEquals("model", prepared.history().get(1).role());
        assertFalse(prepared.history().toString().contains("PRIVATE_GRADE"));
    }

    @Test
    void retryReusesTheUnansweredUserMessageAndExcludesLocalFallbacksFromContext() {
        var f = new Fixture();
        var bad = f.message(1L, "ASSISTANT", "SIMULATED", "Unrelated old article");
        var good = f.message(2L, "ASSISTANT", "GEMINI", "Bạn dùng giấy xác nhận để làm gì?");
        var pending = f.message(3L, "STUDENT", null, "để thực tập");
        when(f.messages.findByConversation_ConversationIdOrderByCreatedAtAsc(10L))
                .thenReturn(List.of(bad, good, pending));
        var form = new ChatMessageForm();
        form.setConversationId(10L);
        form.setRetryMessageId(3L);
        form.setMessage("để thực tập");
        var result = f.service.prepare(form, f.user);
        assertEquals(3L, result.userMessageId());
        assertEquals(1, result.history().size());
        assertEquals("model", result.history().get(0).role());
        verify(f.messages, never()).save(any());
    }

    @Test
    void anotherAccountCannotReuseAConversation() {
        var f = new Fixture();
        var form = new ChatMessageForm();
        form.setConversationId(10L);
        form.setMessage("hello");
        var other = new Account();
        other.setAccountId(2L);
        when(f.accounts.findById(2L)).thenReturn(Optional.of(other));
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        f.service.prepare(
                                form, new SessionUser(2L, "other", "Other", "STUDENT", "cs1")));
    }

    private static class Fixture {
        final ConversationRepository conversations = mock(ConversationRepository.class);
        final MessageRepository messages = mock(MessageRepository.class);
        final AccountRepository accounts = mock(AccountRepository.class);
        final MessageAttachmentService attachments = mock(MessageAttachmentService.class);
        final ChatPersistenceService service =
                new ChatPersistenceService(conversations, messages, accounts, attachments);
        final SessionUser user = new SessionUser(1L, "demo", "Demo", "STUDENT", "cs1");

        Fixture() {
            var a = new Account();
            a.setAccountId(1L);
            a.setRole("STUDENT");
            when(accounts.findById(1L)).thenReturn(Optional.of(a));
            var c = new Conversation();
            c.setConversationId(10L);
            c.setStudent(a);
            when(conversations.findById(10L)).thenReturn(Optional.of(c));
        }

        Message message(Long id, String role, String provider, String body) {
            var m = new Message();
            m.setMessageId(id);
            m.setSenderRole(role);
            m.setProvider(provider);
            m.setBody(body);
            return m;
        }
    }
}
