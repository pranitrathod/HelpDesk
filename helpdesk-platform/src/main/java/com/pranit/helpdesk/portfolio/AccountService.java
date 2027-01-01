package com.pranit.helpdesk.portfolio;

import com.pranit.helpdesk.domain.AppUser;
import com.pranit.helpdesk.domain.Role;
import com.pranit.helpdesk.repository.UserRepository;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("portfolio")
@RequiredArgsConstructor
public class AccountService implements UserDetailsService {
  public record DemoProfile(String name, String role, String password) {
    public String email() {
      return AccountEmails.demoEmail(name);
    }
  }

  public static final List<DemoProfile> DIRECTORY =
      List.of(
          new DemoProfile("Asha Rao", "customer", "customer"),
          new DemoProfile("Kabir Shah", "customer", "customer2"),
          new DemoProfile("Neha Iyer", "customer", "customer3"),
          new DemoProfile("Priya Nair", "admin", "admin"),
          new DemoProfile("Arjun Das", "admin", "admin2"),
          new DemoProfile("Sara Roy", "admin", "admin3"),
          new DemoProfile("Riya Sen", "agent", "agent"),
          new DemoProfile("Dev Patel", "agent", "agent2"),
          new DemoProfile("Meera Joshi", "agent", "agent3"),
          new DemoProfile("Anil Singh", "agent", "agent4"),
          new DemoProfile("Zoya Khan", "agent", "agent5"));

  private final UserRepository users;
  private final PasswordEncoder encoder =
      PasswordEncoderFactories.createDelegatingPasswordEncoder();

  private Optional<AppUser> lookup(String identifier) {
    String normalized = AccountEmails.normalize(identifier);
    return normalized.contains("@")
        ? users.findByEmailIgnoreCase(normalized)
        : users.findByUsernameIgnoreCase(normalized);
  }

  public AppUser account(String identifier) {
    return lookup(identifier)
        .filter(AppUser::isActive)
        .orElseThrow(() -> new UsernameNotFoundException("Unknown account"));
  }

  @Override
  public UserDetails loadUserByUsername(String identifier) {
    AppUser account = account(identifier);
    String role = account.getRole() == Role.USER ? "CUSTOMER" : account.getRole().name();
    return User.withUsername(account.getUsername())
        .password(account.getPasswordHash())
        .roles(role)
        .build();
  }

  @Transactional
  public boolean register(String login, String name, String password, String address) {
    String email = AccountEmails.normalize(address);
    if (!AccountEmails.validForCustomer(email)
        || login.matches("(?:agent|customer|admin)[0-9]*")
        || !login.matches("[a-z][a-z0-9._-]{3,23}")
        || !name.matches("[a-zA-Z][a-zA-Z .'-]{1,39}")
        || !validPassword(password)) return false;
    if (lookup(login).isPresent() || lookup(email).isPresent()) return false;
    users.saveAndFlush(new AppUser(name, login, email, encoder.encode(password), Role.USER, false));
    return true;
  }

  static boolean validPassword(String password) {
    return !password.isBlank()
        && password.length() >= 8
        && password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= 72;
  }

  public String publicEmail(DemoProfile profile) {
    return users
        .findByUsernameIgnoreCase(profile.name())
        .filter(AppUser::isDemo)
        .map(AppUser::getEmail)
        .filter(email -> email.endsWith("@example.com"))
        .orElse("");
  }

  public boolean needsEmail(String login) {
    return account(login).getEmail() == null;
  }

  @Transactional
  public boolean addMissingEmail(String login, String address, String password) {
    String email = AccountEmails.normalize(address);
    AppUser current = users.findForUpdate(account(login).getId()).orElseThrow();
    if (current.isDemo()
        || current.getEmail() != null
        || !AccountEmails.validForCustomer(email)
        || lookup(email).isPresent()
        || !encoder.matches(password, current.getPasswordHash())) return false;
    current.addEmail(email);
    users.flush();
    return true;
  }

  AppUser createDemo(DemoProfile profile) {
    Role role =
        switch (profile.role()) {
          case "admin" -> Role.ADMIN;
          case "agent" -> Role.AGENT;
          default -> Role.USER;
        };
    return users.saveAndFlush(
        new AppUser(
            profile.name(),
            AccountEmails.normalize(profile.name()),
            profile.email(),
            encoder.encode(profile.password()),
            role,
            true));
  }
}
