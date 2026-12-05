package edu.myhug.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import edu.myhug.domain.Conversation;
import edu.myhug.repository.ConversationRepository;
import edu.myhug.repository.MessageRepository;
import edu.myhug.web.SessionUser;

import org.junit.jupiter.api.Test;

import java.util.Optional;

class AssistantConversationServiceTest {
    private final ConversationRepository conversations = mock(ConversationRepository.class);
    private final MessageRepository messages = mock(MessageRepository.class);
    private final AssistantConversationService service =
            new AssistantConversationService(conversations, messages);
    private final SessionUser student =
            new SessionUser(12L, "student", "Student", "STUDENT", "cs1");

    @Test
    void deleteOnlyRemovesOwnedAssistantConversationAndItsMessages() {
        var conversation = new Conversation();
        conversation.setConversationId(8L);
        when(conversations.findByConversationIdAndStudent_AccountIdAndSupportCaseIsNull(8L, 12L))
                .thenReturn(Optional.of(conversation));
        service.deleteOne(8L, student);
        verify(messages).deleteByConversation_ConversationId(8L);
        verify(conversations).delete(conversation);
    }

    @Test
    void cannotDeleteAnotherStudentsOrSupportCaseConversation() {
        when(conversations.findByConversationIdAndStudent_AccountIdAndSupportCaseIsNull(8L, 12L))
                .thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> service.deleteOne(8L, student));
        verifyNoInteractions(messages);
        verify(conversations, never()).delete(any());
    }
}
