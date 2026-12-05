package edu.myhug.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "Accounts")
@Getter
@Setter
@NoArgsConstructor
public class Account {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "AccountId")
    private Long accountId;

    @Column(name = "Username", nullable = false, unique = true, length = 50)
    private String username;

    @Column(name = "PasswordHash", nullable = false, length = 100)
    private String passwordHash;

    @Column(name = "FullName", nullable = false, length = 120)
    private String fullName;

    @Column(name = "Email", nullable = false, unique = true, length = 160)
    private String email;

    @Column(name = "Phone", length = 20)
    private String phone;

    @Column(name = "StudentId", length = 30)
    private String studentId;

    @Column(name = "BirthYear")
    private Short birthYear;

    @Column(name = "Role", nullable = false, length = 20)
    private String role;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "CampusId")
    private Campus campus;

    @Column(name = "Department", length = 100)
    private String department;

    @Column(name = "Active", nullable = false)
    private boolean active = true;

    @Column(name = "CreatedAt", nullable = false)
    private LocalDateTime createdAt;
}
