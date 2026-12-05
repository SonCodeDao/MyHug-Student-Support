package edu.myhug.repository;

import edu.myhug.domain.SupportCaseEvent;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SupportCaseEventRepository extends JpaRepository<SupportCaseEvent, Long> {
    @EntityGraph(attributePaths = {"actor", "previousAssignee", "newAssignee"})
    List<SupportCaseEvent> findBySupportCase_CaseIdOrderByCreatedAtAscEventIdAsc(Long caseId);
}
