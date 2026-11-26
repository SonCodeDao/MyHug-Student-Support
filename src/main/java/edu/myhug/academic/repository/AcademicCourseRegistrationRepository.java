package edu.myhug.academic.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import edu.myhug.academic.domain.AcademicCourseRegistration;

public interface AcademicCourseRegistrationRepository extends JpaRepository<AcademicCourseRegistration, Long> {
    List<AcademicCourseRegistration> findByStudentCodeAndTermIdAndStatusOrderByCreatedAtAsc(String studentCode, String termId, String status);
    List<AcademicCourseRegistration> findByStudentCodeAndStatusOrderByCreatedAtDesc(String studentCode, String status);
    Optional<AcademicCourseRegistration> findByRegistrationIdAndStudentCodeAndStatus(Long registrationId, String studentCode, String status);
    long countBySectionCodeAndStatus(String sectionCode, String status);
}
