package edu.myhug.academic.repository;

import edu.myhug.academic.domain.AcademicSection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AcademicSectionRepository extends JpaRepository<AcademicSection, String> {
  List<AcademicSection> findByTermIdAndCampusIdAndActiveTrueOrderByDayOfWeekAscStartsAtAsc(
      String termId, String campusId);
}
