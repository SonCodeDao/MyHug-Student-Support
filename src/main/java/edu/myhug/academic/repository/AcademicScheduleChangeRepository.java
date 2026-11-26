package edu.myhug.academic.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import edu.myhug.academic.domain.AcademicScheduleChangeRequest;

public interface AcademicScheduleChangeRepository extends JpaRepository<AcademicScheduleChangeRequest, Long> {
    List<AcademicScheduleChangeRequest> findByStudentCodeOrderByCreatedAtDesc(String studentCode);
    List<AcademicScheduleChangeRequest> findByStatusOrderByCreatedAtAsc(String status);
    Optional<AcademicScheduleChangeRequest> findByRequestIdAndStatus(Long requestId, String status);
    boolean existsByRegistrationIdAndStatus(Long registrationId, String status);
}
