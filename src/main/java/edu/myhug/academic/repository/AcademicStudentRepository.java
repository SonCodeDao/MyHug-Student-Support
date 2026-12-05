package edu.myhug.academic.repository;

import edu.myhug.academic.domain.AcademicStudent;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AcademicStudentRepository extends JpaRepository<AcademicStudent, String> {
    Optional<AcademicStudent> findByAccountId(Long accountId);
}
