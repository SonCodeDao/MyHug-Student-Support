package edu.myhug.academic.repository;

import edu.myhug.academic.domain.AcademicEnrollment;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AcademicEnrollmentRepository extends JpaRepository<AcademicEnrollment, Long> {
    List<AcademicEnrollment> findByStudentCodeOrderByTermIdDescCourseCodeAscAttemptDesc(
            String studentCode);
}
