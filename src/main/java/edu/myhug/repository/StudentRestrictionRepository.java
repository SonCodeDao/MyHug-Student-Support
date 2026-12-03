package edu.myhug.repository;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import edu.myhug.domain.StudentRestriction;

public interface StudentRestrictionRepository extends JpaRepository<StudentRestriction, Long> {
    @EntityGraph(attributePaths = { "student", "createdBy", "revokedBy" })
    Optional<StudentRestriction> findFirstByStudent_AccountIdAndRevokedAtIsNullAndExpiresAtAfterOrderByCreatedAtDesc(
            Long studentId, LocalDateTime now);

    @EntityGraph(attributePaths = { "student", "createdBy", "revokedBy" })
    Optional<StudentRestriction> findByRestrictionId(Long restrictionId);
}
