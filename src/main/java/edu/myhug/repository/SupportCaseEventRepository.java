package edu.myhug.repository;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import edu.myhug.domain.SupportCaseEvent;

public interface SupportCaseEventRepository extends JpaRepository<SupportCaseEvent, Long> {
    @EntityGraph(attributePaths = {"actor", "previousAssignee", "newAssignee"})
    List<SupportCaseEvent> findBySupportCase_CaseIdOrderByCreatedAtAscEventIdAsc(Long caseId);
}
