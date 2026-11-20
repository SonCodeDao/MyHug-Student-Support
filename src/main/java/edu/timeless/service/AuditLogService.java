package edu.timeless.service;

import java.time.LocalDateTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import edu.timeless.domain.Account;
import edu.timeless.domain.AuditLog;
import edu.timeless.repository.AccountRepository;
import edu.timeless.repository.AuditLogRepository;
import edu.timeless.web.SessionUser;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AuditLogService {
    private final AuditLogRepository auditLogs;
    private final AccountRepository accounts;

    @Transactional
    public void record(SessionUser sessionUser, String path, String method, String result) {
        AuditLog log = new AuditLog();
        if (sessionUser != null) {
            Account account = accounts.getReferenceById(sessionUser.accountId());
            log.setAccount(account);
        }
        log.setPath(path.length() > 300 ? path.substring(0, 300) : path);
        log.setHttpMethod(method.length() > 10 ? method.substring(0, 10) : method);
        String action = method + " " + path;
        log.setAction(action.length() > 100 ? action.substring(0, 100) : action);
        log.setResult(result);
        log.setCreatedAt(LocalDateTime.now());
        auditLogs.save(log);
    }
}
