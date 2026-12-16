package edu.myhug.repository;

import edu.myhug.domain.SupportCase;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SupportCaseRepository extends JpaRepository<SupportCase, Long> {
  long countByStudent_AccountIdAndStatusIn(Long studentId, List<String> statuses);

  @EntityGraph(attributePaths = {"campus", "service"})
  Page<SupportCase> findByStudent_AccountIdOrderByUpdatedAtDesc(Long studentId, Pageable pageable);

  @EntityGraph(attributePaths = {"campus", "service", "assignee", "pendingAssignee"})
  Page<SupportCase> findByStudent_AccountIdAndStatusInOrderByUpdatedAtDesc(
      Long studentId, List<String> statuses, Pageable pageable);

  @EntityGraph(attributePaths = {"student", "campus", "service", "assignee"})
  Page<SupportCase> findByCampus_CampusIdOrderByUpdatedAtDesc(String campusId, Pageable pageable);

  @EntityGraph(attributePaths = {"student", "campus", "service", "assignee", "pendingAssignee"})
  Page<SupportCase> findByCampus_CampusIdAndStatusInOrderByUpdatedAtDesc(
      String campusId, List<String> statuses, Pageable pageable);

  @EntityGraph(attributePaths = {"student", "service", "assignee", "pendingAssignee"})
  @Query("""
      select c from SupportCase c
      left join c.assignee owner
      left join c.pendingAssignee recipient
      where c.campus.campusId = :campus and c.status in :statuses
      and ((owner is null and c.status = 'OPEN') or owner.accountId = :staffId
           or recipient.accountId = :staffId)
      order by c.updatedAt desc
      """)
  Page<SupportCase> findVisibleToStaff(
      @Param("campus") String campus, @Param("staffId") Long staffId,
      @Param("statuses") List<String> statuses, Pageable pageable);

  @EntityGraph(attributePaths = {"student", "campus", "service", "assignee", "pendingAssignee"})
  Page<SupportCase>
      findByCampus_CampusIdAndService_DepartmentIgnoreCaseAndStatusInOrderByUpdatedAtDesc(
          String campusId, String department, List<String> statuses, Pageable pageable);

  @EntityGraph(attributePaths = {"student", "campus", "service", "assignee"})
  List<SupportCase> findByCampus_CampusIdAndStatusOrderByUpdatedAtDesc(
      String campusId, String status);

  @EntityGraph(attributePaths = {"student", "campus", "service", "assignee"})
  List<SupportCase> findByStatusOrderByUpdatedAtDesc(String status);

  @EntityGraph(attributePaths = {"student", "campus", "service", "assignee"})
  List<SupportCase> findByStudent_AccountIdAndStatusInOrderByUpdatedAtDesc(
      Long studentId, List<String> statuses);

  @EntityGraph(attributePaths = {"student", "campus", "service", "assignee", "pendingAssignee"})
  Optional<SupportCase> findByCaseIdAndStudent_AccountId(Long caseId, Long studentId);

  @EntityGraph(attributePaths = {"assignee"})
  Optional<SupportCase> findByCaseNumberIgnoreCaseAndStudent_AccountId(
      String caseNumber, Long studentId);

  @EntityGraph(attributePaths = {"student", "campus", "service", "assignee", "pendingAssignee"})
  Optional<SupportCase> findByCaseId(Long caseId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select c from SupportCase c where c.caseId = :caseId")
  Optional<SupportCase> findForUpdate(@Param("caseId") Long caseId);

  @EntityGraph(attributePaths = {"student", "campus", "service", "assignee"})
  List<SupportCase> findTop12ByCampus_CampusIdAndStatusInOrderByCreatedAtAsc(
      String campusId, List<String> statuses);

  long countByCampus_CampusIdAndStatusIn(String campusId, List<String> statuses);

  long countByCampus_CampusIdAndService_DepartmentIgnoreCaseAndStatusIn(
      String campusId, String department, List<String> statuses);

  long countByStatus(String status);

  long countByChannel(String channel);

  long countByStatusIn(List<String> statuses);

  long countByStatusInAndSlaDueAtBefore(List<String> statuses, java.time.LocalDateTime dateTime);

  @Query("select c.status as status, count(c) as total from SupportCase c group by c.status")
  List<CaseStatusCount> countCasesByStatus();

  @Query(
      "select c.status as status, count(c) as total from SupportCase c where"
          + " c.campus.campusId = :campusId group by c.status")
  List<CaseStatusCount> countCasesByStatusAndCampus(@Param("campusId") String campusId);

  interface CaseStatusCount {
    String getStatus();

    long getTotal();
  }

  @Query(
      "select c from SupportCase c where c.campus.campusId = :campusId and (:status is null"
          + " or c.status = :status) and (:serviceId is null or c.service.serviceId ="
          + " :serviceId) order by c.updatedAt desc")
  Page<SupportCase> searchStaffQueue(
      @Param("campusId") String campusId,
      @Param("status") String status,
      @Param("serviceId") String serviceId,
      Pageable pageable);
}
