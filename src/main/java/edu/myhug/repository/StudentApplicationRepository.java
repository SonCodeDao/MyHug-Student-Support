package edu.myhug.repository;

import edu.myhug.domain.StudentApplication;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StudentApplicationRepository extends JpaRepository<StudentApplication, Long> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select a from StudentApplication a where a.applicationId = :id")
  Optional<StudentApplication> findForUpdate(@Param("id") long id);

  java.util.List<StudentApplication> findByStudentIdOrderByUpdatedAtDesc(Long studentId);

  java.util.List<StudentApplication> findByCampusIdOrderByUpdatedAtDesc(String campusId);
}
