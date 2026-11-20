package edu.timeless.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import edu.timeless.domain.Feedback;

public interface FeedbackRepository extends JpaRepository<Feedback, Long> {
    @EntityGraph(attributePaths = { "account", "supportCase" })
    Optional<Feedback> findBySupportCase_CaseIdAndAccount_AccountId(Long caseId, Long accountId);

    boolean existsBySupportCase_CaseIdAndAccount_AccountId(Long caseId, Long accountId);

    long countBySupportCaseIsNotNull();

    @Query("select coalesce(avg(f.rating), 0) from Feedback f where f.supportCase is not null")
    Double averageCaseRating();
}
