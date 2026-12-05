package edu.myhug.campus.repository;

import edu.myhug.campus.domain.CampusRoom;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.*;

public interface CampusRoomRepository extends JpaRepository<CampusRoom, String> {
    List<CampusRoom> findByCampusIdOrderByCodeAsc(String campusId);

    Optional<CampusRoom> findByCampusIdAndCode(String campusId, String code);
}
