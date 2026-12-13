package edu.myhug.repository;

import edu.myhug.domain.ApplicationEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ApplicationEventRepository extends JpaRepository<ApplicationEvent, Long> {
  boolean existsByApplicationIdAndActionAndActorId(Long applicationId, String action, Long actorId);

  java.util.List<ApplicationEvent> findByApplicationIdOrderByCreatedAtAscEventIdAsc(
      Long applicationId);
}
