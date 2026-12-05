package edu.myhug.repository;

import edu.myhug.domain.StudentApplication;

import org.springframework.data.jpa.repository.JpaRepository;

public interface StudentApplicationRepository extends JpaRepository<StudentApplication, Long> {
    java.util.List<StudentApplication> findByStudentIdOrderByUpdatedAtDesc(Long studentId);

    java.util.List<StudentApplication> findByCampusIdOrderByUpdatedAtDesc(String campusId);
}
