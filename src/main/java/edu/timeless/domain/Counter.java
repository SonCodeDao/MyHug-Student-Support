package edu.timeless.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "Counters")
@Getter
@Setter
@NoArgsConstructor
public class Counter {
    @Id
    @Column(name = "CounterId", length = 20)
    private String counterId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "CampusId", nullable = false)
    private Campus campus;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ServiceId", nullable = false)
    private CampusService service;

    @Column(name = "Name", nullable = false, length = 80)
    private String name;

    @Column(name = "IsOpen", nullable = false)
    private boolean open = true;

    @Column(name = "IsPaused", nullable = false)
    private boolean paused;
}
