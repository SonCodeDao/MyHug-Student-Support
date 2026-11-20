package edu.myhug.campus.repository;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
import edu.myhug.campus.domain.CampusRoom;
public interface CampusRoomRepository extends JpaRepository<CampusRoom,String> {
 List<CampusRoom> findByCampusIdOrderByCodeAsc(String campusId);
 Optional<CampusRoom> findByCampusIdAndCode(String campusId,String code);
}
