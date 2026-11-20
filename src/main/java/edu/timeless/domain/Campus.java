package edu.timeless.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "Campuses")
@Getter
@Setter
@NoArgsConstructor
public class Campus {
    @Id
    @Column(name = "CampusId", length = 20)
    private String campusId;

    @Column(name = "Name", nullable = false, length = 100)
    private String name;

    @Column(name = "Address", nullable = false, length = 255)
    private String address;

    @Column(name = "Active", nullable = false)
    private boolean active = true;
}
