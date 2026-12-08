package edu.myhug.academic.repository;

import edu.myhug.academic.domain.AcademicProgram;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AcademicProgramRepository extends JpaRepository<AcademicProgram, String> {
  List<AcademicProgram> findAllByOrderByNameAsc();
}
