package edu.myhug.academic.repository;

import edu.myhug.academic.domain.AcademicStudent;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface AcademicStudentRepository extends JpaRepository<AcademicStudent, String> {
  Optional<AcademicStudent> findByAccountId(Long accountId);

  long countByAccountIdIsNull();

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select s from AcademicStudent s where s.accountId is null order by s.studentCode")
  java.util.List<AcademicStudent> lockUnlinkedStudents();

  java.util.List<AcademicStudent> findByClassNameAndCampusIdOrderByStudentCodeAsc(
      String className, String campusId);
}
