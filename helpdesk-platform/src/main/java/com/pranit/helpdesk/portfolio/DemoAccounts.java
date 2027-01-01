package com.pranit.helpdesk.portfolio;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
@Profile("portfolio")
public class DemoAccounts implements UserDetailsService {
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

  private final JdbcTemplate jdbc;
  private final Map<String, UserDetails> samples = new HashMap<>();
  private final PasswordEncoder encoder =
      PasswordEncoderFactories.createDelegatingPasswordEncoder();

  public DemoAccounts(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
    for (var profile : DIRECTORY) {
      samples.put(
          profile.name().toLowerCase(Locale.ROOT),
          User.withUsername(profile.name())
              .password(encoder.encode(profile.password()))
              .roles(profile.role().toUpperCase(Locale.ROOT))
              .build());
    }
  }

  @Override
  public UserDetails loadUserByUsername(String username) {
    String login = username.toLowerCase(Locale.ROOT);
    // Spring erases credentials on the authenticated principal after sign-in.
    if (samples.containsKey(login)) return User.withUserDetails(samples.get(login)).build();
    return jdbc
        .queryForList(
            "select password_hash from customer_accounts where login=?", String.class, login)
        .stream()
        .findFirst()
        .map(hash -> User.withUsername(login).password(hash).roles("CUSTOMER").build())
        .orElseThrow(() -> new UsernameNotFoundException("Unknown account"));
  }

  public boolean register(String login, String name, String password) {
    if (samples.containsKey(login)
        || login.matches("(?:agent|customer|admin)[0-9]*")
        || !login.matches("[a-z][a-z0-9._-]{3,23}")
        || !name.matches("[a-zA-Z][a-zA-Z .'-]{1,39}")
        || password.isBlank()
        || password.length() < 8
        || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) return false;
    try {
      jdbc.update(
          "insert into customer_accounts(login, display_name, password_hash) values (?,?,?)",
          login,
          name,
          encoder.encode(password));
      return true;
    } catch (DuplicateKeyException taken) {
      return false;
    }
  }

  public Account account(String login) {
    for (var profile : DIRECTORY) {
      if (profile.name().equalsIgnoreCase(login))
        return new Account(profile.name(), profile.name(), profile.role());
    }
    return jdbc
        .queryForList(
            "select display_name from customer_accounts where login=?", String.class, login)
        .stream()
        .findFirst()
        .map(name -> new Account(login, name, "customer"))
        .orElseThrow(() -> new UsernameNotFoundException("Unknown account"));
  }
}
