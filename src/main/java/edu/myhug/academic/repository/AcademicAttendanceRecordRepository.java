package edu.myhug.academic.repository;

import edu.myhug.academic.domain.AcademicAttendanceRecord;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AcademicAttendanceRecordRepository
    extends JpaRepository<AcademicAttendanceRecord, Long> {
  List<AcademicAttendanceRecord> findBySessionIdOrderByStudentCodeAsc(Long sessionId);

  Optional<AcademicAttendanceRecord> findBySessionIdAndStudentCode(
      Long sessionId, String studentCode);

  boolean existsBySessionId(Long sessionId);
}
