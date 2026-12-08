package edu.myhug.academic.repository;

import edu.myhug.academic.domain.AcademicEnrollment;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AcademicEnrollmentRepository extends JpaRepository<AcademicEnrollment, Long> {
  List<AcademicEnrollment> findByStudentCodeOrderByTermIdDescCourseCodeAscAttemptDesc(
      String studentCode);
}
