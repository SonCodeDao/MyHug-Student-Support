package edu.myhug.academic.repository;

import edu.myhug.academic.domain.AcademicCourse;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AcademicCourseRepository extends JpaRepository<AcademicCourse, String> {
    List<AcademicCourse> findAllByOrderByCourseCodeAsc();

    List<AcademicCourse> findByProgramIdOrProgramIdIsNullOrderByCourseCodeAsc(String programId);
}
