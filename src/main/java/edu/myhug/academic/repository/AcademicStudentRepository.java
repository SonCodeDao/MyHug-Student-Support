package edu.myhug.academic.repository;

import edu.myhug.academic.domain.AcademicStudent;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AcademicStudentRepository extends JpaRepository<AcademicStudent, String> {
  Optional<AcademicStudent> findByAccountId(Long accountId);

  java.util.List<AcademicStudent> findByClassNameAndCampusIdOrderByStudentCodeAsc(
      String className, String campusId);
}
