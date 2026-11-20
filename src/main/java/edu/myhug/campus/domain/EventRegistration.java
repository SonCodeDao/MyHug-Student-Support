package edu.myhug.campus.domain;

import java.time.LocalDateTime;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name="EventRegistrations")
@Getter @Setter @NoArgsConstructor
public class EventRegistration {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
    @Column(name="RegistrationId")
    private Long registrationId;

    @Column(name="EventId")
    private Long eventId;

    @Column(name="AccountId")
    private Long accountId;

    @Column(name="Status", length=20)
    private String status;

    @Column(name="CreatedAt")
    private LocalDateTime createdAt;

}
