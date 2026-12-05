package edu.myhug.service;

import edu.myhug.repository.ConversationRepository;
import edu.myhug.repository.MessageRepository;
import edu.myhug.web.SessionUser;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AssistantConversationService {
    private final ConversationRepository conversations;
    private final MessageRepository messages;

    @Transactional
    public void deleteOne(long conversationId, SessionUser user) {
        var conversation =
                conversations
                        .findByConversationIdAndStudent_AccountIdAndSupportCaseIsNull(
                                conversationId, user.accountId())
                        .orElseThrow(() -> new IllegalArgumentException("Conversation not found."));
        messages.deleteByConversation_ConversationId(conversationId);
        conversations.delete(conversation);
    }

    @Transactional
    public int deleteAll(SessionUser user) {
        var own =
                conversations.findByStudent_AccountIdAndSupportCaseIsNullOrderByUpdatedAtDesc(
                        user.accountId());
        for (var conversation : own) {
            messages.deleteByConversation_ConversationId(conversation.getConversationId());
            conversations.delete(conversation);
        }
        return own.size();
    }
}
