package edu.myhug.service;

import edu.myhug.domain.Account;
import edu.myhug.repository.AccountRepository;

import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;

import lombok.RequiredArgsConstructor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.env.Environment;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Locale;

import static org.springframework.transaction.event.TransactionPhase.AFTER_COMMIT;

@Service
@RequiredArgsConstructor
public class StudentEmailNotificationService {
    private static final Logger log =
            LoggerFactory.getLogger(StudentEmailNotificationService.class);

    private final ApplicationEventPublisher events;
    private final AccountRepository accounts;
    private final ObjectProvider<JavaMailSender> mailSenders;
    private final Environment environment;

    @Value("${myhug.mail.enabled:false}")
    private boolean enabled;

    @Value("${myhug.mail.from:}")
    private String fromAddress;

    @Value("${myhug.mail.base-url:http://localhost:8080}")
    private String baseUrl;

    public void queueStudentUpdate(
            Long accountId, String title, String summary, String actionPath) {
        if (!enabled || accountId == null || title == null || title.isBlank()) return;
        events.publishEvent(
                new StudentEmailNotice(
                        accountId, title.trim(), summary, safeActionPath(actionPath)));
    }

    @Async("studentEmailExecutor")
    @TransactionalEventListener(phase = AFTER_COMMIT, fallbackExecution = true)
    public void sendAfterCommit(StudentEmailNotice notice) {
        if (!enabled || notice == null) return;

        Account student = accounts.findById(notice.accountId()).orElse(null);
        if (student == null || !student.isActive() || !"STUDENT".equals(student.getRole())) return;

        String recipient = student.getEmail() == null ? "" : student.getEmail().trim();
        if (!isSendableAddress(recipient)) {
            log.debug(
                    "Skipping email for demo or invalid student address, accountId={}",
                    student.getAccountId());
            return;
        }

        String host = environment.getProperty("spring.mail.host", "").trim();
        String username = environment.getProperty("spring.mail.username", "").trim();
        String password = environment.getProperty("spring.mail.password", "");
        String from = fromAddress == null || fromAddress.isBlank() ? username : fromAddress.trim();
        JavaMailSender sender = mailSenders.getIfAvailable();
        if (host.isBlank()
                || username.isBlank()
                || password.isBlank()
                || from.isBlank()
                || sender == null) {
            log.info(
                    "Email is enabled but SMTP configuration is incomplete; accountId={}",
                    student.getAccountId());
            return;
        }

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(recipient);
        message.setSubject("MyHug · " + cleanHeader(notice.title(), 150));
        message.setText(buildBody(student, notice));

        try {
            sender.send(message);
            log.info("Sent MyHug student update email, accountId={}", student.getAccountId());
        } catch (RuntimeException exception) {
            // Email is supplementary; a provider outage must not roll back the in-app update.
            log.warn(
                    "Could not send MyHug update email, accountId={}",
                    student.getAccountId(),
                    exception);
        }
    }

    static boolean isSendableAddress(String address) {
        if (address == null || address.isBlank()) return false;
        try {
            InternetAddress parsed = new InternetAddress(address, true);
            parsed.validate();
            String domain = parsed.getAddress().substring(parsed.getAddress().lastIndexOf('@') + 1)
                    .toLowerCase(Locale.ROOT);
            return !domain.endsWith(".demo")
                    && !domain.endsWith(".test")
                    && !domain.endsWith(".invalid")
                    && !domain.endsWith(".localhost")
                    && !domain.equals("example.com")
                    && !domain.equals("example.net")
                    && !domain.equals("example.org");
        } catch (AddressException exception) {
            return false;
        }
    }

    private String buildBody(Account student, StudentEmailNotice notice) {
        String root = baseUrl == null ? "http://localhost:8080" : baseUrl.trim();
        while (root.endsWith("/")) root = root.substring(0, root.length() - 1);
        String summary = notice.summary() == null ? "" : notice.summary().trim();
        if (summary.length() > 1000) summary = summary.substring(0, 1000) + "…";
        return "Xin chào "
                + student.getFullName()
                + ",\n\nMyHug vừa cập nhật thông tin liên quan đến bạn.\n\n"
                + notice.title()
                + (summary.isBlank() ? "" : "\n" + summary)
                + "\n\nXem chi tiết: "
                + root
                + notice.actionPath()
                + "\n\nĐây là email tự động từ MyHug. "
                + "Bạn vẫn có thể xem thông báo trong cổng sinh viên.";
    }

    private String safeActionPath(String path) {
        if (path == null || !path.startsWith("/") || path.startsWith("//")) {
            return "/student/notifications";
        }
        return path;
    }

    private String cleanHeader(String value, int maxLength) {
        String clean = value.replace('\r', ' ').replace('\n', ' ').trim();
        return clean.length() > maxLength ? clean.substring(0, maxLength) : clean;
    }

    public record StudentEmailNotice(
            Long accountId, String title, String summary, String actionPath) {}
}
