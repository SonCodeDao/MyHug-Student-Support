package edu.myhug.repository;

import edu.myhug.domain.StudentRestriction;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudentRestrictionRepository extends JpaRepository<StudentRestriction, Long> {
  @EntityGraph(attributePaths = {"student", "createdBy", "revokedBy"})
  Optional<StudentRestriction>
      findFirstByStudent_AccountIdAndRevokedAtIsNullAndExpiresAtAfterOrderByCreatedAtDesc(
          Long studentId, LocalDateTime now);

  @EntityGraph(attributePaths = {"student", "createdBy", "revokedBy"})
  Optional<StudentRestriction> findByRestrictionId(Long restrictionId);
}
