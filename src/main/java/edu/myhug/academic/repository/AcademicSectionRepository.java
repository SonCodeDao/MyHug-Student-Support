package edu.myhug.academic.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import edu.myhug.academic.domain.AcademicSection;

public interface AcademicSectionRepository extends JpaRepository<AcademicSection, String> {
    List<AcademicSection> findByTermIdAndCampusIdAndActiveTrueOrderByDayOfWeekAscStartsAtAsc(String termId, String campusId);
}
