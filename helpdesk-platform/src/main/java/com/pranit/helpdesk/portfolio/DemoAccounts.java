package com.pranit.helpdesk.portfolio;

import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.stereotype.Service;

@Service
@Profile("portfolio")
public class DemoAccounts extends InMemoryUserDetailsManager {
  public record Account(String login, String name, String role) {}

  // Only the public sample directory contains autofill credentials.
  public record DemoProfile(String name, String role, String password) {}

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

  private final java.util.Map<String, Account> accounts =
      new java.util.concurrent.ConcurrentHashMap<>();
  private final org.springframework.security.crypto.password.PasswordEncoder encoder =
      PasswordEncoderFactories.createDelegatingPasswordEncoder();

  public DemoAccounts() {
    for (DemoProfile profile : DIRECTORY) {
      add(new Account(profile.name(), profile.name(), profile.role()), profile.password());
    }
  }

  private void add(Account account, String password) {
    createUser(
        User.withUsername(account.login())
            .password(encoder.encode(password))
            .roles(account.role().toUpperCase(java.util.Locale.ROOT))
            .build());
    accounts.put(account.login().toLowerCase(java.util.Locale.ROOT), account);
  }

  public synchronized boolean register(String login, String name, String password) {
    if (accounts.size() >= 300
        || accounts.containsKey(login)
        || login.matches("(?:agent|customer|admin)[0-9]*")
        || !login.matches("[a-z][a-z0-9._-]{3,23}")
        || !name.matches("[a-zA-Z][a-zA-Z .'-]{1,39}")
        || password.isBlank()
        || password.length() < 8
        || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
      return false;
    }
    add(new Account(login, name, "customer"), password);
    return true;
  }

  public Account account(String login) {
    return accounts.get(login.toLowerCase(java.util.Locale.ROOT));
  }
}
