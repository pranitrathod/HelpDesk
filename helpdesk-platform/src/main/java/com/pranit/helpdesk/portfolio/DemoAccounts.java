package com.pranit.helpdesk.portfolio;

import com.pranit.helpdesk.domain.AppUser;
import com.pranit.helpdesk.domain.Role;
import com.pranit.helpdesk.repository.UserRepository;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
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
public class DemoAccounts implements UserDetailsService {
  public record Account(String login, String name, String role) {}

  // Only the public sample directory contains autofill credentials.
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

  private final JdbcTemplate jdbc;
  private final AccountEmails emails;
  private final UserRepository users;
  private final Map<String, UserDetails> samples = new HashMap<>();
  private final PasswordEncoder encoder =
      PasswordEncoderFactories.createDelegatingPasswordEncoder();

  public DemoAccounts(JdbcTemplate jdbc, AccountEmails emails, UserRepository users) {
    this.emails = emails;
    this.users = users;
    this.jdbc = jdbc;
    for (var profile : DIRECTORY) {
      samples.put(
          profile.name().toLowerCase(Locale.ROOT),
          User.withUsername(profile.name())
              .password(encoder.encode(profile.password()))
              .roles(profile.role().toUpperCase(Locale.ROOT))
              .build());
      samples.put(profile.email(), samples.get(AccountEmails.normalize(profile.name())));
    }
  }

  @Override
  public UserDetails loadUserByUsername(String username) {
    String identifier = AccountEmails.normalize(username);
    String login =
        identifier.contains("@") && !samples.containsKey(identifier)
            ? emails
                .loginFor(identifier)
                .map(AccountEmails::normalize)
                .orElseThrow(() -> new UsernameNotFoundException("Unknown account"))
            : identifier;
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

  @Transactional
  public boolean register(String login, String name, String password, String address) {
    String email = AccountEmails.normalize(address);
    if (!AccountEmails.validForCustomer(email)) return false;
    if (samples.containsKey(login)
        || login.matches("(?:agent|customer|admin)[0-9]*")
        || !login.matches("[a-z][a-z0-9._-]{3,23}")
        || !name.matches("[a-zA-Z][a-zA-Z .'-]{1,39}")
        || password.isBlank()
        || password.length() < 8
        || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) return false;
    jdbc.update(
        "insert into customer_accounts(login, display_name, password_hash) values (?,?,?)",
        login,
        name,
        encoder.encode(password));
    var user = users.saveAndFlush(new AppUser(name + " (Customer)", email, "disabled", Role.USER));
    jdbc.update("insert into registered_users(login,user_id) values (?,?)", login, user.getId());
    return true;
  }

  public boolean needsEmail(String login) {
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            """
            select count(*) > 0 from registered_users r join app_users u on u.id=r.user_id
            where r.login=? and u.email like '%@example.invalid'
            """,
            Boolean.class, login));
  }

  @Transactional
  public boolean addMissingEmail(String login, String address, String password) {
    String email = AccountEmails.normalize(address);
    if (!AccountEmails.validForCustomer(email)
        || !needsEmail(login)
        || !encoder.matches(password, loadUserByUsername(login).getPassword())) return false;
    return jdbc.update(
            """
update app_users set email=? where id=(select user_id from registered_users where login=?)
and email like '%@example.invalid'
""",
            email, login)
        == 1;
  }

  public long registeredId(Account account) {
    var ids =
        jdbc.queryForList(
            "select user_id from registered_users where login=?", Long.class, account.login());
    if (!ids.isEmpty()) return ids.get(0);
    // A legacy signup may never have opened its first workspace.
    var row =
        users.saveAndFlush(
            new AppUser(
                account.name() + " (Customer)",
                account.login() + "@example.invalid",
                "disabled",
                Role.USER));
    jdbc.update(
        "insert into registered_users(login,user_id) values (?,?)", account.login(), row.getId());
    return row.getId();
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
