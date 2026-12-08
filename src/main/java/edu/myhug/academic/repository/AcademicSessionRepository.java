package edu.myhug.academic.repository;

import edu.myhug.academic.domain.AcademicSession;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AcademicSessionRepository extends JpaRepository<AcademicSession, Long> {
  List<AcademicSession> findByClassNameAndCampusIdAndStartsAtBetweenOrderByStartsAtAsc(
      String className,
      String campusId,
      java.time.LocalDateTime start,
      java.time.LocalDateTime end);
}
