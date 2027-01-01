package com.pranit.helpdesk.portfolio;

import com.pranit.helpdesk.domain.AppUser;
import com.pranit.helpdesk.domain.Priority;
import com.pranit.helpdesk.domain.Role;
import com.pranit.helpdesk.domain.TicketStatus;
import com.pranit.helpdesk.dto.CreateTicketRequest;
import com.pranit.helpdesk.dto.UpdateStatusRequest;
import com.pranit.helpdesk.portfolio.SupportAccessService.Member;
import com.pranit.helpdesk.repository.UserRepository;
import com.pranit.helpdesk.service.TicketService;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("portfolio")
@RequiredArgsConstructor
class DemoDataSeeder implements ApplicationRunner {
  private final TicketService tickets;
  private final TicketPayments payments;
  private final UserRepository users;
  private final AccountService accounts;
  private final JdbcTemplate jdbc;

  @Value("${helpdesk.staff.username:}")
  private String staffUsername;

  @Value("${helpdesk.staff.email:}")
  private String staffEmail;

  @Value("${helpdesk.staff.password:}")
  private String staffPassword;

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    jdbc.queryForObject(
        "select scope from support_scopes where scope='DEMO' for update", String.class);
    if (jdbc.queryForObject("select count(*) from app_users where demo=true", Long.class) == 0) {
      Map<String, Member> people = new LinkedHashMap<>();
      for (var profile : AccountService.DIRECTORY) {
        people.put(profile.name(), Member.from(accounts.createDemo(profile)));
      }
      seed(people);
    }
    // Private staff can be provisioned only by the operator, never by public signup.
    if (!staffUsername.isBlank()) {
      String login = AccountEmails.normalize(staffUsername);
      String email = AccountEmails.normalize(staffEmail);
      var existing = users.findByUsernameIgnoreCase(login);
      if (existing.isEmpty()
          && login.matches("[a-z][a-z0-9._-]{3,23}")
          && AccountEmails.validForCustomer(email)
          && AccountService.validPassword(staffPassword)) {
        users.saveAndFlush(
            new AppUser(
                "Support administrator",
                login,
                email,
                PasswordEncoderFactories.createDelegatingPasswordEncoder().encode(staffPassword),
                Role.ADMIN,
                false));
      }
    }
  }

  void seed(Map<String, Member> people) {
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
