package edu.myhug.service;

import edu.myhug.domain.Account;
import edu.myhug.repository.AccountRepository;
import edu.myhug.repository.CampusRepository;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("local")
@org.springframework.core.annotation.Order(10)
@RequiredArgsConstructor
public class DemoDataInitializer implements CommandLineRunner {
  private static final String PLACEHOLDER_HASH = "BOOTSTRAP_BCRYPT_HASH";
  static final java.util.Map<String, String> DEMO_USERNAMES =
      java.util.Map.ofEntries(
          java.util.Map.entry("demo.student", "an.demo"),
          java.util.Map.entry("demo.student2", "vy.demo"),
          java.util.Map.entry("sv20260003", "minhanh.demo"),
          java.util.Map.entry("sv20260004", "phamanh.demo"),
          java.util.Map.entry("sv20260005", "hoanganh.demo"),
          java.util.Map.entry("demo.staff", "nam.demo"),
          java.util.Map.entry("demo.staff.affairs", "tram.demo"),
          java.util.Map.entry("demo.staff.finance", "khang.demo"),
          java.util.Map.entry("demo.staff.exams", "linh.demo"),
          java.util.Map.entry("demo.manager-affairs", "thu.demo"),
          java.util.Map.entry("demo.supervisor", "quynhanh.demo"),
          java.util.Map.entry("demo.admin", "phuong.demo"));
  private final AccountRepository accounts;
  private final CampusRepository campuses;
  private final PasswordEncoder passwordEncoder;

  @Override
  @Transactional
  public void run(String... args) {
    DEMO_USERNAMES.forEach((oldName, newName) ->
        accounts.findByUsernameIgnoreCase(oldName).filter(Account::isActive).ifPresent(account -> {
          if (accounts.existsByUsernameIgnoreCase(newName)) {
            throw new IllegalStateException("Tên đăng nhập demo bị trùng: " + newName);
          }
          account.setUsername(newName);
          account.setPasswordHash(passwordEncoder.encode("123"));
          accounts.save(account);
        }));

    seedAccount(
        "an.demo",
        "123",
        "Nguyễn Minh An",
        "student@myhug.demo",
        "0900000001",
        "SV20260001",
        (short) 2004,
        "STUDENT",
        "cs1");
    seedAccount(
        "nam.demo",
        "123",
        "Trần Hoàng Nam",
        "staff@myhug.demo",
        "0900000002",
        null,
        null,
        "STAFF",
        "cs1",
        "Phòng công tác sinh viên");
    seedAccount(
        "tram.demo",
        "123",
        "Nguyễn Bảo Trâm",
        "staff.affairs@myhug.demo",
        "0900000015",
        null,
        null,
        "STAFF",
        "cs1",
        "Phòng công tác sinh viên");
    seedAccount(
        "khang.demo",
        "123",
        "Võ Minh Khang",
        "staff.finance@myhug.demo",
        "0900000016",
        null,
        null,
        "STAFF",
        "cs1",
        "Phòng công tác sinh viên");
    seedAccount(
        "linh.demo",
        "123",
        "Đặng Ngọc Linh",
        "staff.exams@myhug.demo",
        "0900000017",
        null,
        null,
        "STAFF",
        "cs1",
        "Phòng công tác sinh viên");
    seedAccount(
        "quynhanh.demo",
        "123",
        "Phạm Quỳnh Anh",
        "supervisor@myhug.demo",
        "0900000004",
        null,
        null,
        "SUPERVISOR",
        "cs1");
    seedAccount(
        "thu.demo",
        "123",
        "Trần Minh Thư",
        "manager.affairs@myhug.demo",
        "0900000012",
        null,
        null,
        "DEPARTMENT_MANAGER",
        "cs1",
        "Phòng công tác sinh viên");
    seedAccount(
        "dung.demo", "123", "Nguyễn Minh Dũng", "manager.records@myhug.demo",
        "0900000024", null, null, "DEPARTMENT_MANAGER", "cs1", "Phòng hồ sơ sinh viên");
    seedAccount(
        "mai.demo", "123", "Lê Ngọc Mai", "staff.records@myhug.demo",
        "0900000025", null, null, "STAFF", "cs1", "Phòng hồ sơ sinh viên");
    seedAccount(
        "phuong.demo",
        "123",
        "Lê Thu Phương",
        "admin@myhug.demo",
        "0900000003",
        null,
        null,
        "ADMIN",
        "cs1");
  }

  private void seedAccount(
      String username,
      String demoPassword,
      String name,
      String email,
      String phone,
      String studentId,
      Short birthYear,
      String role,
      String campusId) {
    seedAccount(
        username, demoPassword, name, email, phone, studentId, birthYear, role, campusId, null);
  }

  private void seedAccount(
      String username,
      String demoPassword,
      String name,
      String email,
      String phone,
      String studentId,
      Short birthYear,
      String role,
      String campusId,
      String department) {
    Account account = accounts.findByUsernameIgnoreCase(username).orElseGet(Account::new);
    boolean isNew = account.getAccountId() == null;
    boolean needsSave = isNew || PLACEHOLDER_HASH.equals(account.getPasswordHash());
    if (isNew) {
      account.setUsername(username);
      account.setFullName(name);
      account.setEmail(email);
      account.setPhone(phone);
      account.setStudentId(studentId);
      account.setBirthYear(birthYear);
      account.setRole(role);
      account.setCampus(campuses.findById(campusId).orElse(null));
      account.setActive(true);
      account.setCreatedAt(LocalDateTime.now());
    }
    if (department != null
        && (isNew || account.getDepartment() == null || account.getDepartment().isBlank())) {
      account.setDepartment(department);
      needsSave = true;
    }
    if (needsSave) {
      account.setPasswordHash(passwordEncoder.encode(demoPassword));
      accounts.save(account);
    }
  }
}
