package edu.myhug.domain;

import jakarta.persistence.*;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "ApplicationEvents")
@Getter
@Setter
public class ApplicationEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "EventId")
    private Long eventId;

    @Column(name = "ApplicationId")
    private Long applicationId;

    @Column(name = "ActorId")
    private Long actorId;

    @Column(name = "ActorName", length = 120)
    private String actorName;

    @Column(name = "Action", length = 40)
    private String action;

    @Column(name = "Note", length = 2000)
    private String note;

    @Column(name = "Internal")
    private boolean internal;

    @Column(name = "CreatedAt")
    private LocalDateTime createdAt;
}
