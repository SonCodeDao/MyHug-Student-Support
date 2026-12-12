package edu.myhug.service;

import edu.myhug.repository.AccountRepository;
import edu.myhug.web.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthenticationService {
  private final AccountRepository accounts;
  private final PasswordEncoder passwordEncoder;
  private final Environment environment;

  @Transactional(readOnly = true)
  public SessionUser authenticate(String username, String password) {
    return accounts
        .findByUsernameIgnoreCase(username.trim())
        .filter(
            account ->
                account.isActive()
                    && (environment.acceptsProfiles(Profiles.of("local"))
                        || !DemoDataInitializer.DEMO_USERNAMES.containsValue(
                            account.getUsername().toLowerCase(java.util.Locale.ROOT)))
                    && passwordEncoder.matches(password, account.getPasswordHash()))
        .map(
            account ->
                new SessionUser(
                    account.getAccountId(),
                    account.getUsername(),
                    account.getFullName(),
                    account.getRole(),
                    account.getCampus() == null ? null : account.getCampus().getCampusId(),
                    account.getDepartment()))
        .orElse(null);
  }
}
