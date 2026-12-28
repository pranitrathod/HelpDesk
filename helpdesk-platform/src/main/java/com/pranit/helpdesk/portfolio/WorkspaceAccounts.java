package com.pranit.helpdesk.portfolio;

import com.pranit.helpdesk.domain.*;
import com.pranit.helpdesk.repository.UserRepository;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("portfolio")
public class WorkspaceAccounts {
  private final JdbcTemplate jdbc;
  private final UserRepository users;
  public WorkspaceAccounts(JdbcTemplate jdbc, UserRepository users) {
    this.jdbc = jdbc;
    this.users = users;
  }

  public record Member(long id, String team, String login, String role, String email) {}
  private static final String MEMBERS = """
      select m.user_id,m.team,m.login,u.role,u.email from desk_members m
      join app_users u on m.user_id=u.id where u.active=true and
      """;

  private List<Member> find(String condition, String value) {
    return jdbc.query(MEMBERS + condition, (r,i) -> new Member(r.getLong(1), r.getString(2),
        r.getString(3), "USER".equals(r.getString(4)) ? "customer" :
        r.getString(4).toLowerCase(Locale.ROOT), r.getString(5)), value);
  }

  public Member member(String login) {
    return find("m.login=?",login.toLowerCase(Locale.ROOT)).stream().findFirst()
        .orElseThrow(() -> new UsernameNotFoundException("Account unavailable"));
  }

  public List<Member> team(String team) {
    return find("m.team=? order by m.login",team);
  }

  public UserDetails authenticate(String login) {
    Member m = member(login);
    return User.withUsername(m.login()).password(users.findById(m.id()).orElseThrow().getPasswordHash())
        .roles(m.role().toUpperCase(Locale.ROOT)).build();
  }

  public String invite(Member admin, String role) {
    if (!admin.role().equals("admin") || !Set.of("customer","agent","admin").contains(role))
      throw new IllegalArgumentException("Invalid invitation");
    String code = UUID.randomUUID().toString();
    jdbc.update("insert into desk_invites values (?,?,?,?)",code,admin.team(),role,
        Timestamp.from(Instant.now().plusSeconds(86400)));
    return code;
  }

  @Transactional
  public void register(String name, String password, String code, boolean create) {
    String login = name.trim().toLowerCase(Locale.ROOT);
    if (!login.matches("[a-z][a-z0-9._-]{3,39}") || Set.of("admin","customer","agent").contains(login)
        || password.isBlank() || password.length()<12 || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72)
      throw new IllegalArgumentException("Check account details");
    String team = UUID.randomUUID().toString();
    Role role = Role.ADMIN;
    if (!create) {
      var invitations = jdbc.query("select team,member_role from desk_invites where code=? and expires_at>current_timestamp for update",
          (row,i) -> List.of(row.getString(1),row.getString(2)),code.trim());
      if (invitations.isEmpty()) throw new IllegalArgumentException("Invalid invitation");
      team = invitations.get(0).get(0);
      role = switch(invitations.get(0).get(1)) {
        case "agent" -> Role.AGENT;
        case "customer" -> Role.USER;
        case "admin" -> Role.ADMIN;
        default -> throw new IllegalArgumentException("Invalid role");
      };
      jdbc.update("delete from desk_invites where code=?",code.trim());
    }
    String hash = PasswordEncoderFactories.createDelegatingPasswordEncoder().encode(password);
    var account = users.save(new AppUser(login,login+"@members.invalid",hash,role));
    jdbc.update("insert into desk_members values (?,?,?)",account.getId(),login,team);
  }
}
