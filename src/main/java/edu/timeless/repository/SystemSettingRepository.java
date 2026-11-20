package edu.timeless.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import edu.timeless.domain.SystemSetting;

public interface SystemSettingRepository extends JpaRepository<SystemSetting, String> { }
