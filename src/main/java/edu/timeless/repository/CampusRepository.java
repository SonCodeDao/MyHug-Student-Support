package edu.timeless.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import edu.timeless.domain.Campus;

public interface CampusRepository extends JpaRepository<Campus, String> {
    List<Campus> findByActiveTrueOrderByNameAsc();
}
