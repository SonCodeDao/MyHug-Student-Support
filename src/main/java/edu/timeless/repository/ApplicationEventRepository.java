package edu.timeless.repository;

import edu.timeless.domain.ApplicationEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ApplicationEventRepository extends JpaRepository<ApplicationEvent, Long> {
    java.util.List<ApplicationEvent> findByApplicationIdOrderByCreatedAtAscEventIdAsc(Long applicationId);
}
