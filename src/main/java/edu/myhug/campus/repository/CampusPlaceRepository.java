package edu.myhug.campus.repository;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
import edu.myhug.campus.domain.CampusPlace;
public interface CampusPlaceRepository extends JpaRepository<CampusPlace,String> {
 List<CampusPlace> findByCampusIdOrderByCodeAsc(String campusId);
}
