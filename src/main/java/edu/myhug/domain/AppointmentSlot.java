package edu.myhug.domain;

import jakarta.persistence.*;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "AppointmentSlots")
@Getter
@Setter
public class AppointmentSlot {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "SlotId")
    private Long slotId;

    @Column(name = "StaffId")
    private Long staffId;

    @Column(name = "CampusId", length = 20)
    private String campusId;

    @Column(name = "AdvisorName", length = 120)
    private String advisorName;

    @Column(name = "Topic", length = 120)
    private String topic;

    @Column(name = "Location", length = 180)
    private String location;

    @Column(name = "StartsAt")
    private LocalDateTime startsAt;

    @Column(name = "EndsAt")
    private LocalDateTime endsAt;

    @Column(name = "Active")
    private boolean active;
}
