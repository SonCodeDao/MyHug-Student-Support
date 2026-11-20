package edu.myhug.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import edu.myhug.domain.SystemSetting;

public interface SystemSettingRepository extends JpaRepository<SystemSetting, String> { }
