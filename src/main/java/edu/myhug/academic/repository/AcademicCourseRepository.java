package edu.myhug.academic.repository;

import edu.myhug.academic.domain.AcademicCourse;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AcademicCourseRepository extends JpaRepository<AcademicCourse, String> {
  List<AcademicCourse> findAllByOrderByCourseCodeAsc();

  List<AcademicCourse> findByProgramIdOrProgramIdIsNullOrderByCourseCodeAsc(String programId);
}
