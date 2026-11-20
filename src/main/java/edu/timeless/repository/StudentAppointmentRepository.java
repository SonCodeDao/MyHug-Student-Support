package edu.timeless.repository;

import edu.timeless.domain.StudentAppointment;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudentAppointmentRepository extends JpaRepository<StudentAppointment, Long> {
    java.util.List<StudentAppointment> findByStudentIdOrderByCreatedAtDesc(Long studentId);
    java.util.List<StudentAppointment> findByStatus(String status);
    boolean existsBySlotIdAndStatus(Long slotId, String status);
}
