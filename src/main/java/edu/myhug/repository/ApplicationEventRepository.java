package edu.myhug.repository;

import edu.myhug.domain.ApplicationEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ApplicationEventRepository extends JpaRepository<ApplicationEvent, Long> {
  @org.springframework.data.jpa.repository.Query("""
      select e.applicationId from ApplicationEvent e
      where e.applicationId in :ids and e.action in ('RESUBMITTED', 'COUNTER_SUPPLEMENT')
        and not exists (select later.eventId from ApplicationEvent later
          where later.applicationId = e.applicationId and later.eventId > e.eventId
            and later.action <> 'NOTE')
      """)
  java.util.Set<Long> findRecentlySupplemented(
      @org.springframework.data.repository.query.Param("ids") java.util.Collection<Long> ids);

  java.util.Optional<ApplicationEvent> findFirstByApplicationIdAndActionOrderByEventIdAsc(
      Long applicationId, String action);

  boolean existsByApplicationIdAndActionAndActorId(Long applicationId, String action, Long actorId);

  java.util.List<ApplicationEvent> findByApplicationIdOrderByCreatedAtAscEventIdAsc(
      Long applicationId);
}
