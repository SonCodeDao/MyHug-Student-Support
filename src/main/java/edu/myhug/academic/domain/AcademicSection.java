package edu.myhug.academic.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalTime;

@Entity
@Table(name = "AcademicSections")
@Getter
@Setter
@NoArgsConstructor
public class AcademicSection {
    @Id
    @Column(name = "SectionCode", length = 32)
    private String sectionCode;

    @Column(name = "CourseCode", nullable = false, length = 20)
    private String courseCode;

    @Column(name = "TermId", nullable = false, length = 20)
    private String termId;

    @Column(name = "CampusId", nullable = false, length = 20)
    private String campusId;

    @Column(name = "DayOfWeek", nullable = false)
    private int dayOfWeek;

    @Column(name = "StartsAt", nullable = false)
    private LocalTime startsAt;

    @Column(name = "EndsAt", nullable = false)
    private LocalTime endsAt;

    @Column(name = "Room", nullable = false, length = 60)
    private String room;

    @Column(name = "Lecturer", nullable = false, length = 120)
    private String lecturer;

    @Column(name = "Capacity", nullable = false)
    private int capacity;

    @Column(name = "Active", nullable = false)
    private boolean active = true;
}
