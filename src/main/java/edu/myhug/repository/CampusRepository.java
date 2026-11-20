package edu.myhug.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import edu.myhug.domain.Campus;

public interface CampusRepository extends JpaRepository<Campus, String> {
    List<Campus> findByActiveTrueOrderByNameAsc();
}
