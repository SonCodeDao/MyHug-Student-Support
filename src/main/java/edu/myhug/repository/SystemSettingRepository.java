package edu.myhug.repository;

import edu.myhug.domain.SystemSetting;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SystemSettingRepository extends JpaRepository<SystemSetting, String> {}
