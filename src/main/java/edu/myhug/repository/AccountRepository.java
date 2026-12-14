package edu.myhug.repository;

import edu.myhug.domain.Account;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountRepository extends JpaRepository<Account, Long> {
  @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  @org.springframework.data.jpa.repository.Query("select a from Account a where a.accountId = :id")
  Optional<Account> lockByAccountId(@org.springframework.data.repository.query.Param("id") Long id);

  @EntityGraph(attributePaths = "campus")
  Optional<Account> findByAccountId(Long accountId);

  Optional<Account> findByUsernameIgnoreCase(String username);

  Optional<Account> findByStudentIdIgnoreCase(String studentId);

  boolean existsByEmailIgnoreCase(String email);

  boolean existsByEmailIgnoreCaseAndAccountIdNot(String email, Long accountId);

  boolean existsByUsernameIgnoreCase(String username);

  long countByRoleAndActiveTrue(String role);

  long countByRole(String role);

  @EntityGraph(attributePaths = {"campus"})
  java.util.List<Account> findAllByOrderByUsernameAsc();

  @EntityGraph(attributePaths = {"campus"})
  java.util.List<Account> findByRoleInAndActiveTrueOrderByFullNameAsc(java.util.List<String> roles);

  @EntityGraph(attributePaths = {"campus"})
  java.util.List<Account> findByCampus_CampusIdAndRoleInAndActiveTrueOrderByFullNameAsc(
      String campusId, java.util.List<String> roles);

  @EntityGraph(attributePaths = {"campus"})
  java.util.List<Account>
      findByCampus_CampusIdAndDepartmentIgnoreCaseAndRoleInAndActiveTrueOrderByFullNameAsc(
          String campusId, String department, java.util.List<String> roles);

  java.util.Optional<Account> findFirstByCampus_CampusIdAndRoleAndActiveTrueOrderByCreatedAtAsc(
      String campusId, String role);
}
