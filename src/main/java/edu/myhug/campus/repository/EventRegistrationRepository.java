package edu.myhug.campus.repository;

import edu.myhug.campus.domain.EventRegistration;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.*;

public interface EventRegistrationRepository extends JpaRepository<EventRegistration, Long> {
    Optional<EventRegistration> findByEventIdAndAccountId(Long eventId, Long accountId);

    long countByEventIdAndStatus(Long eventId, String status);

    List<EventRegistration> findByAccountIdAndStatusOrderByCreatedAtDesc(
            Long accountId, String status);
}
