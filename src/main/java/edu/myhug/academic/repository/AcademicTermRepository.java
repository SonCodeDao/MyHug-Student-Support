package edu.myhug.academic.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import edu.myhug.academic.domain.AcademicTerm;

public interface AcademicTermRepository extends JpaRepository<AcademicTerm, String> {
    List<AcademicTerm> findAllByOrderByStartsOnDesc();
}
