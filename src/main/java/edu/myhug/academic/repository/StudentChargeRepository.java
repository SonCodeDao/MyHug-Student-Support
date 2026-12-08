package edu.myhug.academic.repository;

import edu.myhug.academic.domain.StudentCharge;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudentChargeRepository extends JpaRepository<StudentCharge, Long> {
  List<StudentCharge> findByStudentCodeOrderByDueOnDesc(String studentCode);
}
