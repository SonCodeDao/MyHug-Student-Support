package edu.myhug.repository;

import edu.myhug.domain.Counter;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CounterRepository extends JpaRepository<Counter, String> {
  @EntityGraph(attributePaths = {"campus", "service"})
  List<Counter> findByCampus_CampusIdAndOpenTrueOrderByNameAsc(String campusId);

  @EntityGraph(attributePaths = {"campus", "service"})
  List<Counter> findByCampus_CampusIdOrderByNameAsc(String campusId);

  @EntityGraph(attributePaths = {"campus", "service"})
  List<Counter> findAllByOrderByNameAsc();
}
