package edu.myhug.campus.repository;

import edu.myhug.campus.domain.EventRegistration;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventRegistrationRepository extends JpaRepository<EventRegistration, Long> {
  Optional<EventRegistration> findByEventIdAndAccountId(Long eventId, Long accountId);

  long countByEventIdAndStatus(Long eventId, String status);

  List<EventRegistration> findByAccountIdAndStatusOrderByCreatedAtDesc(
      Long accountId, String status);
}
