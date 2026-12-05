package edu.myhug.repository;

import edu.myhug.domain.WorkShift;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface WorkShiftRepository extends JpaRepository<WorkShift, Long> {
    @EntityGraph(attributePaths = {"staff", "campus", "counter"})
    List<WorkShift> findTop50ByStatusAndStartsAtGreaterThanEqualOrderByStartsAtAsc(
            String status, LocalDateTime from);

    boolean existsByStaff_AccountIdAndStatusAndStartsAtLessThanAndEndsAtGreaterThan(
            Long staffId, String status, LocalDateTime endsBefore, LocalDateTime startsAfter);

    boolean existsByCounter_CounterIdAndStatusAndStartsAtLessThanAndEndsAtGreaterThan(
            String counterId, String status, LocalDateTime endsBefore, LocalDateTime startsAfter);
}
