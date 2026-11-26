package edu.myhug.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import edu.myhug.domain.Message;

public interface MessageRepository extends JpaRepository<Message, Long> {
    List<Message> findByConversation_ConversationIdOrderByCreatedAtAsc(Long conversationId);
    void deleteByConversation_ConversationId(Long conversationId);
}
