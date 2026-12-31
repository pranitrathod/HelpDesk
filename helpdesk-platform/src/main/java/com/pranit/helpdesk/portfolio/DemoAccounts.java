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

  public static final List<Account> PEOPLE =
      List.of(
          new Account("customer", "Asha Rao", "customer"),
          new Account("customer2", "Kabir Shah", "customer"),
          new Account("customer3", "Neha Iyer", "customer"),
          new Account("admin", "Priya Nair", "admin"),
          new Account("admin2", "Arjun Das", "admin"),
          new Account("admin3", "Sara Roy", "admin"),
          new Account("agent", "Riya Sen", "agent"),
          new Account("agent2", "Dev Patel", "agent"),
          new Account("agent3", "Meera Joshi", "agent"),
          new Account("agent4", "Anil Singh", "agent"),
          new Account("agent5", "Zoya Khan", "agent"));

  private final java.util.Map<String, Account> accounts =
      new java.util.concurrent.ConcurrentHashMap<>();
  private final org.springframework.security.crypto.password.PasswordEncoder encoder =
      PasswordEncoderFactories.createDelegatingPasswordEncoder();

  public DemoAccounts() {
    for (Account account : PEOPLE) add(account, account.login());
  }

  private void add(Account account, String password) {
    createUser(
        User.withUsername(account.login())
            .password(encoder.encode(password))
            .roles(account.role().toUpperCase(java.util.Locale.ROOT))
            .build());
    accounts.put(account.login(), account);
  }

  public synchronized boolean register(String login, String name, String password) {
    if (accounts.size() >= 300
        || accounts.containsKey(login)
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
