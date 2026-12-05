package edu.myhug.campus.service;

import edu.myhug.campus.domain.*;
import edu.myhug.campus.repository.*;
import edu.myhug.repository.CampusRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SchoolDirectoryService {
    private final CampusPlaceRepository places;
    private final CampusRoomRepository rooms;
    private final CampusRepository campuses;

    public List<CampusPlace> places(String campus) {
        return places.findByCampusIdOrderByCodeAsc(campus);
    }

    public List<CampusRoom> rooms(String campus) {
        return rooms.findByCampusIdOrderByCodeAsc(campus);
    }

    public Map<String, RoomView> roomViews(String campus) {
        var map =
                places(campus).stream().collect(Collectors.toMap(CampusPlace::getPlaceId, p -> p));
        String name = campuses.findById(campus).map(c -> c.getName()).orElse(campus);
        return rooms(campus).stream()
                .collect(
                        Collectors.toMap(
                                CampusRoom::getCode,
                                r -> {
                                    var p = map.get(r.getPlaceId());
                                    return new RoomView(r, p, name);
                                }));
    }

    public record RoomView(CampusRoom room, CampusPlace place, String campusName) {
        public String label() {
            return "Phòng "
                    + room.getCode()
                    + " · "
                    + place.getName()
                    + " · Tầng "
                    + room.getFloor()
                    + " · "
                    + campusName;
        }
    }

    public static String roomForProgram(String program) {
        return switch (program) {
            case "WEB" -> "A-201";
            case "MOB" -> "A-202";
            case "DSN" -> "B-301";
            case "MKT" -> "B-302";
            case "ACC" -> "C-201";
            case "HOS" -> "C-202";
            case "ENG" -> "D-401";
            case "LOG" -> "D-402";
            default -> "A-201";
        };
    }
}
