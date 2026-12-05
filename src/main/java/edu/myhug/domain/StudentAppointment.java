package edu.myhug.domain;

import jakarta.persistence.*;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "StudentAppointments")
@Getter
@Setter
public class StudentAppointment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "AppointmentId")
    private Long appointmentId;

    @Column(name = "StudentId")
    private Long studentId;

    @Column(name = "SlotId")
    private Long slotId;

    @Column(name = "Topic", length = 180)
    private String topic;

    @Column(name = "Note", length = 1200)
    private String note;

    @Column(name = "Mode", length = 20)
    private String mode;

    @Column(name = "Status", length = 24)
    private String status;

    @Column(name = "Outcome", length = 1200)
    private String outcome;

    @Column(name = "CreatedAt")
    private LocalDateTime createdAt;

    @Version
    @Column(name = "Version")
    private Long version;
}
