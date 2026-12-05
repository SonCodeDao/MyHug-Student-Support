package edu.myhug.academic.repository;

import edu.myhug.academic.domain.AcademicProgram;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AcademicProgramRepository extends JpaRepository<AcademicProgram, String> {
    List<AcademicProgram> findAllByOrderByNameAsc();
}
