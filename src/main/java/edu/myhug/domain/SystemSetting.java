package edu.myhug.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "SystemSettings")
@Getter
@Setter
@NoArgsConstructor
public class SystemSetting {
    @Id
    @Column(name = "SettingKey", length = 60)
    private String settingKey;

    @Column(name = "SettingValue", nullable = false, length = 500)
    private String settingValue;

    @Column(name = "UpdatedAt", nullable = false)
    private LocalDateTime updatedAt;
}
