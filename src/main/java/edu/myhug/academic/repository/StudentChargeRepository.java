package edu.myhug.academic.repository;

import edu.myhug.academic.domain.StudentCharge;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StudentChargeRepository extends JpaRepository<StudentCharge, Long> {
    List<StudentCharge> findByStudentCodeOrderByDueOnDesc(String studentCode);
}
