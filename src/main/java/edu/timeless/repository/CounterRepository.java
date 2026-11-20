package edu.timeless.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;

import edu.timeless.domain.Counter;

public interface CounterRepository extends JpaRepository<Counter, String> {
    @EntityGraph(attributePaths = { "campus", "service" })
    List<Counter> findByCampus_CampusIdAndOpenTrueOrderByNameAsc(String campusId);
    @EntityGraph(attributePaths = { "campus", "service" })
    List<Counter> findByCampus_CampusIdOrderByNameAsc(String campusId);
    @EntityGraph(attributePaths = { "campus", "service" })
    List<Counter> findAllByOrderByNameAsc();
}
