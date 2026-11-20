package edu.myhug.academic.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import edu.myhug.academic.domain.AcademicCourse;

public interface AcademicCourseRepository extends JpaRepository<AcademicCourse, String> {
    List<AcademicCourse> findAllByOrderByCourseCodeAsc();
    List<AcademicCourse> findByProgramIdOrProgramIdIsNullOrderByCourseCodeAsc(String programId);
}
