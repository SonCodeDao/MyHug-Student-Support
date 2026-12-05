package edu.myhug.academic.repository;

import edu.myhug.academic.domain.AcademicSection;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AcademicSectionRepository extends JpaRepository<AcademicSection, String> {
    List<AcademicSection> findByTermIdAndCampusIdAndActiveTrueOrderByDayOfWeekAscStartsAtAsc(
            String termId, String campusId);
}
