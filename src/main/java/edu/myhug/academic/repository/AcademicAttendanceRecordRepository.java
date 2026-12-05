package edu.myhug.academic.repository;

import edu.myhug.academic.domain.AcademicAttendanceRecord;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AcademicAttendanceRecordRepository
        extends JpaRepository<AcademicAttendanceRecord, Long> {
    List<AcademicAttendanceRecord> findBySessionIdOrderByStudentCodeAsc(Long sessionId);

    Optional<AcademicAttendanceRecord> findBySessionIdAndStudentCode(
            Long sessionId, String studentCode);

    boolean existsBySessionId(Long sessionId);
}
