package com.pranit.helpdesk.portfolio;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("portfolio")
@RequiredArgsConstructor
public class AccountEmails implements ApplicationRunner {
  private final JdbcTemplate jdbc;
  private static final Pattern ADDRESS =
      Pattern.compile(
          "[a-z0-9_%+'-]+(?:[.][a-z0-9_%+'-]+)*@(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?[.])+[a-z]{2,63}");

  static String normalize(String value) {
    return value.strip().toLowerCase(Locale.ROOT);
  }

  static String demoEmail(String name) {
    return normalize(name).replace(' ', '.') + "@example.com";
  }

  static String taggedEmail(String name, String tag) {
    return demoEmail(name).replace("@", "+" + tag + "@");
  }

  static boolean validForCustomer(String email) {
    if (email.length() > 254
        || email.indexOf('@') > 64
        || email.endsWith(".invalid")
        || !ADDRESS.matcher(email).matches()) return false;
    return DemoAccounts.DIRECTORY.stream()
        .noneMatch(
            profile -> email.replaceFirst("[+][^@]*@", "@").equals(demoEmail(profile.name())));
  }

  Optional<String> loginFor(String email) {
    if (email.endsWith(".invalid")) return Optional.empty();
    return jdbc
        .queryForList(
            """
            select coalesce(r.login, m.login) from app_users u
            left join registered_users r on r.user_id = u.id
            left join workspace_members m on m.user_id = u.id
            where u.email = ? and u.active = true and (r.login is not null or m.login is not null)
            """,
            String.class,
            email)
        .stream()
        .findFirst();
  }

  // Copies of a demo persona in different workspaces must have unique addresses.
  String newDemoEmail(String name) {
    return taggedEmail(name, UUID.randomUUID().toString().substring(0, 8));
  }

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    for (var profile : DemoAccounts.DIRECTORY) {
      var ids =
          jdbc.queryForList(
              """
              select u.id from app_users u join workspace_members m on m.user_id=u.id
              where m.login=? and u.email like '%@example.invalid' order by u.id
              """,
              Long.class, profile.name());
      boolean useCanonical = !ids.isEmpty() && loginFor(profile.email()).isEmpty();
      for (long id : ids) {
        String email =
            useCanonical ? profile.email() : taggedEmail(profile.name(), Long.toString(id));
        useCanonical = false;
        jdbc.update(
            "update app_users set email=? where id=? and email like '%@example.invalid'",
            email, id);
      }
    }
  }
}
