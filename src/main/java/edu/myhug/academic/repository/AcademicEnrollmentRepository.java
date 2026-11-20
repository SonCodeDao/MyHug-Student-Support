package edu.myhug.academic.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import edu.myhug.academic.domain.AcademicEnrollment;

public interface AcademicEnrollmentRepository extends JpaRepository<AcademicEnrollment, Long> {
    List<AcademicEnrollment> findByStudentCodeOrderByTermIdDescCourseCodeAscAttemptDesc(String studentCode);
}
