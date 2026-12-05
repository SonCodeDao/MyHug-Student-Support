package edu.myhug.repository;

import edu.myhug.domain.StudentRestriction;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.Optional;

public interface StudentRestrictionRepository extends JpaRepository<StudentRestriction, Long> {
    @EntityGraph(attributePaths = {"student", "createdBy", "revokedBy"})
    Optional<StudentRestriction>
            findFirstByStudent_AccountIdAndRevokedAtIsNullAndExpiresAtAfterOrderByCreatedAtDesc(
                    Long studentId, LocalDateTime now);

    @EntityGraph(attributePaths = {"student", "createdBy", "revokedBy"})
    Optional<StudentRestriction> findByRestrictionId(Long restrictionId);
}
