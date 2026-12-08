package edu.myhug.campus.repository;

import edu.myhug.campus.domain.CampusRoom;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CampusRoomRepository extends JpaRepository<CampusRoom, String> {
  List<CampusRoom> findByCampusIdOrderByCodeAsc(String campusId);

  Optional<CampusRoom> findByCampusIdAndCode(String campusId, String code);
}
