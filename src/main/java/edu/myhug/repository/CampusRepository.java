package edu.myhug.repository;

import edu.myhug.domain.Campus;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CampusRepository extends JpaRepository<Campus, String> {
    List<Campus> findByActiveTrueOrderByNameAsc();
}
