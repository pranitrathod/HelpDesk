package com.pranit.helpdesk.portfolio;

import com.pranit.helpdesk.domain.AppUser;
import com.pranit.helpdesk.domain.Role;
import com.pranit.helpdesk.dto.TicketResponse;
import com.pranit.helpdesk.repository.TicketRepository;
import com.pranit.helpdesk.repository.UserRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@Profile("portfolio")
@RequiredArgsConstructor
public class SupportAccessService {
  private final UserRepository users;
  private final AccountService accounts;
  private final TicketRepository tickets;

  public record Member(long id, String name, String role) {
    static Member from(AppUser person) {
      return new Member(person.getId(), person.getName(), roleName(person.getRole()));
    }

    static Member from(UserRepository.SupportMember person) {
      return new Member(person.getId(), person.getName(), roleName(person.getRole()));
    }

    private static String roleName(Role role) {
      return switch (role) {
        case USER -> "customer";
        case AGENT -> "agent";
        case ADMIN -> "admin";
      };
    }
  }

  public record Viewer(Member self, boolean demo, boolean needsEmail, List<Member> people) {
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
    return new Viewer(Member.from(account), account.isDemo(), account.getEmail() == null, people);
  }

  public List<TicketResponse> visibleTickets(Viewer viewer) {
    return tickets.findVisibleTickets(viewer.customers()).stream()
        .map(TicketResponse::from)
        .toList();
  }

  /** Return the same 404 for archived, missing and inaccessible tickets. */
  public long requireOwner(Viewer viewer, long ticketId) {
    return tickets
        .findRequesterId(ticketId)
        .filter(viewer.customers()::contains)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
  }
}
