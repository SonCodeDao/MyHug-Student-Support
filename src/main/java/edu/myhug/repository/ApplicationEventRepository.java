package edu.myhug.repository;

import edu.myhug.domain.ApplicationEvent;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ApplicationEventRepository extends JpaRepository<ApplicationEvent, Long> {
    java.util.List<ApplicationEvent> findByApplicationIdOrderByCreatedAtAscEventIdAsc(
            Long applicationId);
}
