package edu.myhug.campus.repository;

import edu.myhug.campus.domain.CampusPlace;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CampusPlaceRepository extends JpaRepository<CampusPlace, String> {
  List<CampusPlace> findByCampusIdOrderByCodeAsc(String campusId);
}
