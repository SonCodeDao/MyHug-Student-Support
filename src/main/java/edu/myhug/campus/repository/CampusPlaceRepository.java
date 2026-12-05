package edu.myhug.campus.repository;

import edu.myhug.campus.domain.CampusPlace;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.*;

public interface CampusPlaceRepository extends JpaRepository<CampusPlace, String> {
    List<CampusPlace> findByCampusIdOrderByCodeAsc(String campusId);
}
