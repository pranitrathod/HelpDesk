package com.pranit.helpdesk.portfolio;

import com.pranit.helpdesk.domain.AppUser;
import com.pranit.helpdesk.domain.Role;
import com.pranit.helpdesk.repository.UserRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

@Service
@Profile("portfolio")
@RequiredArgsConstructor
public class SupportAccessService {
  private final UserRepository users;
  private final AccountService accounts;

  public record Member(long id, String name, String role) {
    static Member from(AppUser person) {
      String role =
          switch (person.getRole()) {
            case USER -> "customer";
            case AGENT -> "agent";
            case ADMIN -> "admin";
          };
      return new Member(person.getId(), person.getName(), role);
    }
  }

  public record Viewer(String login, Member self, boolean demo, List<Member> people) {
    public List<Long> customers() {
      if ("customer".equals(self.role())) return List.of(self.id());
      return people.stream()
          .filter(m -> m.role().equals("customer"))
          .map(Member::id)
          .sorted()
          .toList();
    }

    public List<Member> agents() {
      return people.stream().filter(m -> m.role().equals("agent")).toList();
    }

    public String scope() {
      return demo ? "DEMO" : "PRIVATE";
    }
  }

  public Viewer open(String login) {
    var account = accounts.account(login);
    var people =
        account.getRole() == Role.USER
            ? List.of(Member.from(account))
            : users.findByDemoAndActiveTrueOrderById(account.isDemo()).stream()
                .map(Member::from)
                .toList();
    return new Viewer(account.getUsername(), Member.from(account), account.isDemo(), people);
  }
}
