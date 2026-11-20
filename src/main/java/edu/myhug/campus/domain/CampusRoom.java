package edu.myhug.campus.domain;

import java.time.LocalDateTime;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name="CampusRooms")
@Getter @Setter @NoArgsConstructor
public class CampusRoom {
    @Id
    @Column(name="RoomId", length=40)
    private String roomId;

    @Column(name="CampusId", length=20)
    private String campusId;

    @Column(name="PlaceId", length=40)
    private String placeId;

    @Column(name="Code", length=30)
    private String code;

    @Column(name="Floor")
    private int floor;

    @Column(name="Capacity")
    private int capacity;

    @Column(name="Equipment", length=500)
    private String equipment;

}
