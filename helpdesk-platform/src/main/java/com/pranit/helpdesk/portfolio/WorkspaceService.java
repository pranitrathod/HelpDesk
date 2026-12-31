package com.pranit.helpdesk.portfolio;

import com.pranit.helpdesk.domain.*;
import com.pranit.helpdesk.dto.*;
import com.pranit.helpdesk.repository.UserRepository;
import com.pranit.helpdesk.service.TicketService;
import jakarta.servlet.http.*;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@Profile("portfolio")
@RequiredArgsConstructor
public class WorkspaceService {
  private final UserRepository users;
  private final DemoAccounts accounts;
  private final TicketService tickets;
  private final TicketPayments payments;
  private final Map<String, Map<String, Member>> spaces = new HashMap<>();
  private final Map<String, Map<String, Member>> registered = new HashMap<>();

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
    String roleLabel = switch (role) {
      case AGENT -> "Agent";
      case ADMIN -> "Admin";
      default -> "Customer";
    };
    String name = person.name() + " (" + roleLabel + ")";
    var row =
        users.save(new AppUser(name, UUID.randomUUID() + "@example.invalid", "disabled", role));
    return new Member(row.getId(), name, person.role());
  }

  public synchronized Viewer open(
      HttpSession session,
      String key,
      String login,
      HttpServletRequest request,
      HttpServletResponse response) {
    var account = accounts.account(login);
    if (account == null) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    var people = spaces.get(key);
    if (people == null) {
      if (spaces.size() >= 100) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
      key = UUID.randomUUID().toString();
      people = new ConcurrentHashMap<>();
      for (var profile : DemoAccounts.DIRECTORY) {
        people.put(profile.name(), create(accounts.account(profile.name())));
      }
      seed(people);
      spaces.put(key, people);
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
    // Returning customers can only see their own reports, even from another browser.
    if (DemoAccounts.DIRECTORY.stream().noneMatch(p -> p.name().equals(account.login()))) {
      registered.putIfAbsent(account.login(), people);
      people = registered.get(account.login());
      people.computeIfAbsent(account.login(), ignored -> create(account));
    }
    var viewer = new Viewer(account.login(), people.get(account.login()), people);
    session.setAttribute("portfolioViewer", viewer);
    return viewer;
  }

  private void seed(Map<String, Member> people) {
    long asha = people.get("Asha Rao").id();
    long kabir = people.get("Kabir Shah").id();
    long neha = people.get("Neha Iyer").id();
    long admin = people.get("Priya Nair").id();
    long delivery =
        report(
            asha,
            "Replace a damaged keyboard",
            "Two keys arrived broken. Please send a replacement.");
    payments.request(
        asha,
        delivery,
        admin,
        new TicketPayments.Request(
            "Express delivery for replacement keyboard", new BigDecimal("149")));
    report(
        asha,
        "Headphones will not charge",
        "The indicator remains off even after changing cables.");
    long monitor = report(asha, "Monitor warranty", "Please confirm my warranty end date.");
    var status = new UpdateStatusRequest();
    status.setStatus(TicketStatus.RESOLVED);
    tickets.updateStatus(monitor, status, people.get("Dev Patel").id());
    long shipping =
        report(
            kabir,
            "Replacement cable delivery",
            "I requested next-day shipping for my replacement cable.");
    payments.request(
        kabir,
        shipping,
        people.get("Arjun Das").id(),
        new TicketPayments.Request("Next-day delivery for cable", new BigDecimal("99")));
    payments.pay(
        kabir,
        new TicketPayments.Checkout(shipping, TicketPayments.Method.UPI, new BigDecimal("99")));
    report(
        kabir,
        "UPI payment succeeded but order is missing",
        "I paid via UPI on Android. My order is still pending.");
    report(
        neha,
        "No order confirmation after checkout",
        "The payment was debited but I cannot see the order on the website.");
  }

  private long report(long customer, String title, String description) {
    var report = new CreateTicketRequest();
    report.setTitle(title);
    report.setDescription(description);
    report.setPriority(Priority.MEDIUM);
    return tickets.create(customer, report).getId();
  }
}
