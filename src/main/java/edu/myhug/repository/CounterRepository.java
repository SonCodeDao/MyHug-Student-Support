package edu.myhug.repository;

import edu.myhug.domain.Counter;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CounterRepository extends JpaRepository<Counter, String> {
    @EntityGraph(attributePaths = {"campus", "service"})
    List<Counter> findByCampus_CampusIdAndOpenTrueOrderByNameAsc(String campusId);

    @EntityGraph(attributePaths = {"campus", "service"})
    List<Counter> findByCampus_CampusIdOrderByNameAsc(String campusId);

    @EntityGraph(attributePaths = {"campus", "service"})
    List<Counter> findAllByOrderByNameAsc();
}
