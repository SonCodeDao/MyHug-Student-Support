package edu.myhug.repository;

import edu.myhug.domain.QueueTicket;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface QueueTicketRepository extends JpaRepository<QueueTicket, Long> {
    @EntityGraph(attributePaths = {"campus", "service", "counter"})
    List<QueueTicket> findByCampus_CampusIdAndQueueDateOrderByQueueNumberAsc(
            String campusId, LocalDate date);

    @EntityGraph(attributePaths = {"campus", "service", "counter", "student"})
    Optional<QueueTicket> findWithRelationsByTicketId(Long ticketId);

    @EntityGraph(attributePaths = {"campus", "service", "counter", "student"})
    Optional<QueueTicket> findWithRelationsByTicketNumberIgnoreCase(String ticketNumber);

    @EntityGraph(attributePaths = {"campus", "service", "counter"})
    List<QueueTicket> findTop10ByCampus_CampusIdAndQueueDateAndStatusInOrderByQueueNumberAsc(
            String campusId, LocalDate date, List<String> statuses);

    Optional<QueueTicket> findFirstByCampus_CampusIdAndQueueDateAndStatusOrderByQueueNumberAsc(
            String campusId, LocalDate date, String status);

    Optional<QueueTicket>
            findFirstByCampus_CampusIdAndQueueDateAndStatusAndService_ServiceIdOrderByQueueNumberAsc(
                    String campusId, LocalDate date, String status, String serviceId);

    boolean existsByCounter_CounterIdAndQueueDateAndStatusIn(
            String counterId, LocalDate date, List<String> statuses);

    long countByCampus_CampusIdAndQueueDateAndStatus(
            String campusId, LocalDate date, String status);

    long countByStatus(String status);

    @Query(
            "select coalesce(max(t.queueNumber), 0) from QueueTicket t where t.campus.campusId ="
                    + " :campusId and t.queueDate = :date")
    int lastNumberForCampusAndDate(
            @Param("campusId") String campusId, @Param("date") LocalDate date);

    @Query(
            value =
                    "SELECT COALESCE(AVG(CAST(DATEDIFF(SECOND, IssuedAt, CalledAt) AS FLOAT) /"
                            + " 60.0), 0) FROM dbo.QueueTickets WHERE QueueDate = CONVERT(date,"
                            + " GETDATE()) AND CalledAt IS NOT NULL",
            nativeQuery = true)
    Double averageWaitMinutesToday();
}
