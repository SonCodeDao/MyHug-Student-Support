package edu.myhug.academic.repository;

import edu.myhug.academic.domain.AcademicTerm;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AcademicTermRepository extends JpaRepository<AcademicTerm, String> {
  List<AcademicTerm> findAllByOrderByStartsOnDesc();
}
