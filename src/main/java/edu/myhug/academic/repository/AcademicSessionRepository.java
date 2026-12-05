package edu.myhug.academic.repository;

import edu.myhug.academic.domain.AcademicSession;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AcademicSessionRepository extends JpaRepository<AcademicSession, Long> {
    List<AcademicSession> findByClassNameAndCampusIdAndStartsAtBetweenOrderByStartsAtAsc(
            String className,
            String campusId,
            java.time.LocalDateTime start,
            java.time.LocalDateTime end);
}
