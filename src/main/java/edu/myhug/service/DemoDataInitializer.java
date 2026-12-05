package edu.myhug.service;

import edu.myhug.domain.Account;
import edu.myhug.repository.AccountRepository;
import edu.myhug.repository.CampusRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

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
        seedAccount(
                "demo.student",
                "student123",
                "Nguyễn Minh An",
                "student@myhug.demo",
                "0900000001",
                "SV20260001",
                (short) 2004,
                "STUDENT",
                "cs1");
        seedAccount(
                "demo.lecturer",
                "lecturer123",
                "ThS. Vũ Minh Khoa",
                "lecturer@myhug.demo",
                "0900000020",
                null,
                null,
                "LECTURER",
                "cs1");
        seedAccount(
                "demo.staff",
                "staff123",
                "Trần Hoàng Nam",
                "staff@myhug.demo",
                "0900000002",
                null,
                null,
                "STAFF",
                "cs1",
                "Phòng đào tạo");
        seedAccount(
                "demo.staff.affairs",
                "staff123",
                "Nguyễn Bảo Trâm",
                "staff.affairs@myhug.demo",
                "0900000015",
                null,
                null,
                "STAFF",
                "cs1",
                "Phòng công tác sinh viên");
        seedAccount(
                "demo.staff.finance",
                "staff123",
                "Võ Minh Khang",
                "staff.finance@myhug.demo",
                "0900000016",
                null,
                null,
                "STAFF",
                "cs1",
                "Phòng tài chính");
        seedAccount(
                "demo.staff.exams",
                "staff123",
                "Đặng Ngọc Linh",
                "staff.exams@myhug.demo",
                "0900000017",
                null,
                null,
                "STAFF",
                "cs1",
                "Phòng khảo thí");
        seedAccount(
                "demo.supervisor",
                "supervisor123",
                "Phạm Quỳnh Anh",
                "supervisor@myhug.demo",
                "0900000004",
                null,
                null,
                "SUPERVISOR",
                "cs1");
        seedAccount(
                "demo.manager",
                "manager123",
                "Nguyễn Thu Hà",
                "manager.academic@myhug.demo",
                "0900000011",
                null,
                null,
                "DEPARTMENT_MANAGER",
                "cs1",
                "Phòng đào tạo");
        seedAccount(
                "demo.manager-affairs",
                "manager123",
                "Trần Minh Thư",
                "manager.affairs@myhug.demo",
                "0900000012",
                null,
                null,
                "DEPARTMENT_MANAGER",
                "cs1",
                "Phòng công tác sinh viên");
        seedAccount(
                "demo.manager-finance",
                "manager123",
                "Phạm Quốc Bảo",
                "manager.finance@myhug.demo",
                "0900000013",
                null,
                null,
                "DEPARTMENT_MANAGER",
                "cs1",
                "Phòng tài chính");
        seedAccount(
                "demo.manager-exams",
                "manager123",
                "Lê Hoàng Yến",
                "manager.exams@myhug.demo",
                "0900000014",
                null,
                null,
                "DEPARTMENT_MANAGER",
                "cs1",
                "Phòng khảo thí");
        seedAccount(
                "demo.admin",
                "admin123",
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
                username,
                demoPassword,
                name,
                email,
                phone,
                studentId,
                birthYear,
                role,
                campusId,
                null);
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
                && (isNew
                        || account.getDepartment() == null
                        || account.getDepartment().isBlank())) {
            account.setDepartment(department);
            needsSave = true;
        }
        if (needsSave) {
            account.setPasswordHash(passwordEncoder.encode(demoPassword));
            accounts.save(account);
        }
    }
}
