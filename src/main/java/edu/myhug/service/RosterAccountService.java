package edu.myhug.service;

import edu.myhug.academic.repository.AcademicStudentRepository;
import edu.myhug.domain.Account;
import edu.myhug.domain.Campus;
import edu.myhug.repository.AccountRepository;
import edu.myhug.repository.CampusRepository;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RosterAccountService {
  private static final int DEMO_STUDENT_LIMIT = 5;
  private final AcademicStudentRepository students;
  private final AccountRepository accounts;
  private final CampusRepository campuses;
  private final PasswordEncoder passwords;
  private final SecureRandom random = new SecureRandom();

  public long pendingCount() {
    return Math.min(students.countByAccountIdIsNull(), remainingDemoAccounts());
  }

  @Transactional
  public String provision() {
    var pending = students.lockUnlinkedStudents();
    int remaining = remainingDemoAccounts();
    if (pending.isEmpty() || remaining == 0) {
      throw new IllegalArgumentException("Đã đủ tài khoản sinh viên cho bản demo.");
    }
    Map<String, Campus> campusById =
        campuses.findAll().stream()
            .filter(Campus::isActive)
            .collect(Collectors.toMap(Campus::getCampusId, Function.identity()));
    var csv = new StringBuilder("\uFEFFma_sinh_vien,ten_dang_nhap,mat_khau_ban_dau\r\n");
    for (var student : pending.stream().limit(remaining).toList()) {
      String code = student.getStudentCode();
      Campus campus = campusById.get(student.getCampusId());
      if (code == null || !code.matches("[A-Za-z0-9][A-Za-z0-9._-]{2,29}")
          || student.getFullName() == null || student.getFullName().isBlank() || campus == null) {
        throw new IllegalArgumentException("Có hồ sơ thiếu mã, họ tên hoặc cơ sở hoạt động.");
      }
      var existing = accounts.findByStudentIdIgnoreCase(code);
      if (existing.isPresent()) {
        Account account = existing.get();
        if (!"STUDENT".equals(account.getRole())
            || account.getCampus() == null
            || !campus.getCampusId().equals(account.getCampus().getCampusId())) {
          throw new IllegalArgumentException("Tài khoản trùng mã sinh viên nhưng khác vai trò hoặc cơ sở: " + code);
        }
        student.setAccountId(account.getAccountId());
        continue;
      }
      String username = code.toLowerCase(Locale.ROOT);
      String email = username + "@accounts.myhug.example";
      if (accounts.existsByUsernameIgnoreCase(username) || accounts.existsByEmailIgnoreCase(email)) {
        throw new IllegalArgumentException("Tên đăng nhập hoặc email nội bộ đã được dùng: " + username);
      }
      byte[] bytes = new byte[18];
      random.nextBytes(bytes);
      String password = "MH-" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
      var account = new Account();
      account.setUsername(username);
      account.setPasswordHash(passwords.encode(password));
      account.setFullName(student.getFullName());
      account.setEmail(email);
      account.setStudentId(code);
      account.setRole("STUDENT");
      account.setCampus(campus);
      account.setCreatedAt(LocalDateTime.now());
      student.setAccountId(accounts.save(account).getAccountId());
      csv.append(code).append(',').append(username).append(',').append(password).append("\r\n");
    }
    return csv.toString();
  }

  private int remainingDemoAccounts() {
    return (int) Math.max(0, DEMO_STUDENT_LIMIT - accounts.countByRole("STUDENT"));
  }
}
