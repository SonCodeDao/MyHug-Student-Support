package edu.myhug.repository;

import edu.myhug.domain.Notification;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    List<Notification> findTop20ByAccount_AccountIdOrderByCreatedAtDesc(Long accountId);

    long countByAccount_AccountIdAndReadAtIsNull(Long accountId);

    org.springframework.data.domain.Page<Notification> findByAccount_AccountIdOrderByCreatedAtDesc(
            Long accountId, org.springframework.data.domain.Pageable pageable);

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.transaction.annotation.Transactional
    @org.springframework.data.jpa.repository.Query(
            "update Notification n set n.readAt = :readAt where n.account.accountId = :accountId"
                    + " and n.readAt is null")
    int markAllRead(
            @org.springframework.data.repository.query.Param("accountId") Long accountId,
            @org.springframework.data.repository.query.Param("readAt")
                    java.time.LocalDateTime readAt);

    @EntityGraph(attributePaths = {"account"})
    Optional<Notification> findByNotificationIdAndAccount_AccountId(
            Long notificationId, Long accountId);
}
