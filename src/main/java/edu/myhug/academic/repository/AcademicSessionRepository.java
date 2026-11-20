package edu.myhug.academic.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import edu.myhug.academic.domain.AcademicSession;

public interface AcademicSessionRepository extends JpaRepository<AcademicSession, Long> {
    List<AcademicSession> findByClassNameAndCampusIdAndStartsAtBetweenOrderByStartsAtAsc(String className, String campusId, java.time.LocalDateTime start, java.time.LocalDateTime end);
}
