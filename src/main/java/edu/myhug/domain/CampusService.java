package edu.myhug.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "Services")
@Getter
@Setter
@NoArgsConstructor
public class CampusService {
    @Id
    @Column(name = "ServiceId", length = 20)
    private String serviceId;

    @Column(name = "Name", nullable = false, length = 150)
    private String name;

    @Column(name = "Category", nullable = false, length = 60)
    private String category;

    @Column(name = "Department", length = 100)
    private String department;

    @Column(name = "Description", nullable = false, length = 500)
    private String description;

    @Column(name = "AverageMinutes", nullable = false)
    private short averageMinutes;

    @Column(name = "OnlineAvailable", nullable = false)
    private boolean onlineAvailable = true;

    @Column(name = "QueueAvailable", nullable = false)
    private boolean queueAvailable = true;

    @Column(name = "Active", nullable = false)
    private boolean active = true;
}
