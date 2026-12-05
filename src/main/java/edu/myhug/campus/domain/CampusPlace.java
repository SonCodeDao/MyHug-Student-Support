package edu.myhug.campus.domain;

import jakarta.persistence.*;

import lombok.*;

@Entity
@Table(name = "CampusPlaces")
@Getter
@Setter
@NoArgsConstructor
public class CampusPlace {
    @Id
    @Column(name = "PlaceId", length = 40)
    private String placeId;

    @Column(name = "CampusId", length = 20)
    private String campusId;

    @Column(name = "Name", length = 150)
    private String name;

    @Column(name = "Code", length = 20)
    private String code;

    @Column(name = "Kind", length = 30)
    private String kind;

    @Column(name = "Description", length = 1800)
    private String description;

    @Column(name = "Hours", length = 150)
    private String hours;

    @Column(name = "Directions", length = 1200)
    private String directions;

    @Column(name = "X")
    private int x;

    @Column(name = "Y")
    private int y;

    @Column(name = "Accessible")
    private boolean accessible;
}
