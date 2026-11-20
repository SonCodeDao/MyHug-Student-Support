package edu.myhug.academic.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import edu.myhug.academic.domain.AcademicStudent;

public interface AcademicStudentRepository extends JpaRepository<AcademicStudent, String> {
    Optional<AcademicStudent> findByAccountId(Long accountId);
}
