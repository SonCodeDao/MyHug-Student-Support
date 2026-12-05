package edu.myhug.repository;

import edu.myhug.domain.Conversation;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ConversationRepository extends JpaRepository<Conversation, Long> {
    List<Conversation> findByStudent_AccountIdOrderByUpdatedAtDesc(Long accountId);

    List<Conversation> findByStudent_AccountIdAndStatusNotOrderByUpdatedAtDesc(
            Long accountId, String status);

    List<Conversation> findByStudent_AccountIdAndSupportCaseIsNullOrderByUpdatedAtDesc(
            Long accountId);

    List<Conversation> findByStudent_AccountIdAndSupportCaseIsNullAndStatusNotOrderByUpdatedAtDesc(
            Long accountId, String status);

    Optional<Conversation> findByConversationIdAndStudent_AccountIdAndSupportCaseIsNull(
            Long conversationId, Long accountId);

    Optional<Conversation> findFirstBySupportCase_CaseIdOrderByUpdatedAtDesc(Long caseId);
}
