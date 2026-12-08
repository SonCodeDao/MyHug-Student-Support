package edu.myhug.repository;

import edu.myhug.domain.Message;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MessageRepository extends JpaRepository<Message, Long> {
  List<Message> findByConversation_ConversationIdOrderByCreatedAtAsc(Long conversationId);

  void deleteByConversation_ConversationId(Long conversationId);
}
