package edu.myhug.repository;

import edu.myhug.domain.Campus;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CampusRepository extends JpaRepository<Campus, String> {
  List<Campus> findByActiveTrueOrderByNameAsc();
}
