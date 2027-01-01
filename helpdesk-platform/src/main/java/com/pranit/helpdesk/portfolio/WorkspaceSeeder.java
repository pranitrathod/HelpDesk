package com.pranit.helpdesk.portfolio;

import com.pranit.helpdesk.domain.Priority;
import com.pranit.helpdesk.domain.TicketStatus;
import com.pranit.helpdesk.dto.CreateTicketRequest;
import com.pranit.helpdesk.dto.UpdateStatusRequest;
import com.pranit.helpdesk.portfolio.WorkspaceService.Member;
import com.pranit.helpdesk.service.TicketService;
import java.math.BigDecimal;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("portfolio")
@RequiredArgsConstructor
class WorkspaceSeeder {
  private final TicketService tickets;
  private final TicketPayments payments;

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
