package edu.timeless.service;

import java.time.LocalDateTime;

import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import edu.timeless.domain.Account;
import edu.timeless.domain.Campus;
import edu.timeless.repository.AccountRepository;
import edu.timeless.repository.CampusRepository;
import lombok.RequiredArgsConstructor;

@Component
@org.springframework.core.annotation.Order(10)
@RequiredArgsConstructor
public class DemoDataInitializer implements CommandLineRunner {
    private static final String PLACEHOLDER_HASH = "BOOTSTRAP_BCRYPT_HASH";
    private final AccountRepository accounts;
    private final CampusRepository campuses;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(String... args) {
        seedAccount("demo.student", "student123", "Nguyễn Minh An", "student@timeless.demo",
                "0900000001", "SV20260001", (short) 2004, "STUDENT", "cs1");
        seedAccount("demo.staff", "staff123", "Trần Hoàng Nam", "staff@timeless.demo",
                "0900000002", null, null, "STAFF", "cs1");
        seedAccount("demo.supervisor", "supervisor123", "Phạm Quỳnh Anh", "supervisor@timeless.demo",
                "0900000004", null, null, "SUPERVISOR", "cs1");
        seedAccount("demo.admin", "admin123", "Lê Thu Phương", "admin@timeless.demo",
                "0900000003", null, null, "ADMIN", "cs1");
    }

    private void seedAccount(String username, String demoPassword, String name, String email,
            String phone, String studentId, Short birthYear, String role, String campusId) {
        Account account = accounts.findByUsernameIgnoreCase(username).orElseGet(Account::new);
        boolean isNew = account.getAccountId() == null;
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
        if (isNew || PLACEHOLDER_HASH.equals(account.getPasswordHash())) {
            account.setPasswordHash(passwordEncoder.encode(demoPassword));
            accounts.save(account);
        }
    }
}
