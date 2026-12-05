package edu.myhug.repository;

import edu.myhug.domain.AppointmentSlot;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AppointmentSlotRepository extends JpaRepository<AppointmentSlot, Long> {
    java.util.List<AppointmentSlot> findByCampusIdAndActiveTrueAndStartsAtAfterOrderByStartsAtAsc(
            String campusId, java.time.LocalDateTime after);

    boolean existsByStaffIdAndStartsAt(Long staffId, java.time.LocalDateTime startsAt);

    @org.springframework.data.jpa.repository.Lock(
            jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query(
            "select s from AppointmentSlot s where s.slotId = :id")
    java.util.Optional<AppointmentSlot> lockById(
            @org.springframework.data.repository.query.Param("id") Long id);
}
