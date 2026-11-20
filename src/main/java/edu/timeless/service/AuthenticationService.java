package edu.timeless.service;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import edu.timeless.repository.AccountRepository;
import edu.timeless.web.SessionUser;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AuthenticationService {
    private final AccountRepository accounts;
    private final PasswordEncoder passwordEncoder;

    @Transactional(readOnly = true)
    public SessionUser authenticate(String username, String password) {
        return accounts.findByUsernameIgnoreCase(username.trim())
                .filter(account -> account.isActive() && passwordEncoder.matches(password, account.getPasswordHash()))
                .map(account -> new SessionUser(account.getAccountId(), account.getUsername(),
                        account.getFullName(), account.getRole(),
                        account.getCampus() == null ? null : account.getCampus().getCampusId()))
                .orElse(null);
    }
}
