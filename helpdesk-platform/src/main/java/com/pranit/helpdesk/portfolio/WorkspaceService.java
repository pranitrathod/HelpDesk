package com.pranit.helpdesk.portfolio;

import com.pranit.helpdesk.domain.*;
import com.pranit.helpdesk.repository.UserRepository;
import jakarta.servlet.http.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Profile("portfolio")
@RequiredArgsConstructor
public class WorkspaceService {
  private final UserRepository users;
  private final DemoAccounts accounts;
  private final AccountEmails emails;
  private final WorkspaceRepository repository;
  private final WorkspaceSeeder seeder;

  public record Member(long id, String name, String role) {}

  public record Viewer(String login, Member self, Map<String, Member> people) {
    public List<Long> customers() {
      if ("customer".equals(self.role())) return List.of(self.id());
      return people.values().stream()
          .filter(m -> m.role().equals("customer"))
          .map(Member::id)
          .sorted()
          .toList();
    }

    public List<Member> agents() {
      return people.values().stream()
          .filter(m -> m.role().equals("agent"))
          .sorted(Comparator.comparingLong(Member::id))
          .toList();
    }
  }

  private Member create(DemoAccounts.Account person) {
    Role role =
        switch (person.role()) {
          case "agent" -> Role.AGENT;
          case "admin" -> Role.ADMIN;
          default -> Role.USER;
        };
    String roleLabel =
        switch (role) {
          case AGENT -> "Agent";
          case ADMIN -> "Admin";
          default -> "Customer";
        };
    String name = person.name() + " (" + roleLabel + ")";
    var row = users.save(new AppUser(name, emails.newDemoEmail(person.name()), "disabled", role));
    return new Member(row.getId(), name, person.role());
  }

  @Transactional
  public Viewer open(
      HttpSession session,
      String key,
      String login,
      HttpServletRequest request,
      HttpServletResponse response) {
    var account = accounts.account(login);
    boolean registered =
        DemoAccounts.DIRECTORY.stream().noneMatch(p -> p.name().equals(account.login()));
    // Concurrent first sign-ins must choose one durable home for a registered customer.
    String home = registered ? repository.lockHome(account.login()) : null;
    var people = repository.members(home != null ? home : key);
    if (people.isEmpty()) {
      if (home != null)
        throw new ResponseStatusException(HttpStatus.CONFLICT, "Workspace unavailable.");
      key = UUID.randomUUID().toString();
      for (var profile : DemoAccounts.DIRECTORY) {
        var member = create(accounts.account(profile.name()));
        repository.link(key, profile.name(), member.id());
        people.put(profile.name(), member);
      }
      seeder.seed(people);
      response.addHeader(
          "Set-Cookie",
          ResponseCookie.from("HD_WORKSPACE", key)
              .httpOnly(true)
              .secure(request.isSecure())
              .sameSite("Strict")
              .path("/")
              .maxAge(java.time.Duration.ofDays(30))
              .build()
              .toString());
    }
    if (registered && home == null) {
      var member =
          new Member(accounts.registeredId(account), account.name() + " (Customer)", "customer");
      repository.link(key, account.login(), member.id());
      repository.setHome(account.login(), key);
      people.put(account.login(), member);
    }
    var self = people.get(account.login());
    if (self == null) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    var viewer = new Viewer(account.login(), self, Map.copyOf(people));
    session.setAttribute("portfolioViewer", viewer);
    return viewer;
  }
}
