package edu.timeless.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import edu.timeless.domain.Conversation;

public interface ConversationRepository extends JpaRepository<Conversation, Long> {
    List<Conversation> findByStudent_AccountIdOrderByUpdatedAtDesc(Long accountId);
    Optional<Conversation> findFirstBySupportCase_CaseIdOrderByUpdatedAtDesc(Long caseId);
}
