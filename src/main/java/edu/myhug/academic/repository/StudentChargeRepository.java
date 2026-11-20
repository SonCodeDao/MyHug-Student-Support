package edu.myhug.academic.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import edu.myhug.academic.domain.StudentCharge;

public interface StudentChargeRepository extends JpaRepository<StudentCharge, Long> {
    List<StudentCharge> findByStudentCodeOrderByDueOnDesc(String studentCode);
}
