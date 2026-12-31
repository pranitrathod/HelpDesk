package com.pranit.helpdesk.portfolio;

import com.pranit.helpdesk.domain.TicketStatus;
import com.pranit.helpdesk.repository.TicketRepository;
import com.pranit.helpdesk.service.ServiceCatalogService;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Profile("portfolio")
@RequiredArgsConstructor
public class DiagnosisPayments {
  private final TicketRepository tickets;
  private final ServiceCatalogService catalog;
  private final JdbcTemplate jdbc;

  public enum Method { UPI, CARD, DECLINED_CARD }

  public record Checkout(@NotNull @Positive Long ticketId, @NotNull Method method,
                         @NotNull @Positive BigDecimal quotedPrice) {}

  public record Receipt(long ticketId, String reference, BigDecimal amount, Method method, Instant paidAt) {}

  public List<Receipt> history(long customer) {
    return jdbc.query("""
        select ticket_id, reference_id, amount, method, paid_at
        from diagnosis_payments where customer_id = ? order by paid_at desc
        """, (row, index) -> new Receipt(row.getLong("ticket_id"), row.getString("reference_id"),
            row.getBigDecimal("amount"), Method.valueOf(row.getString("method")),
            row.getTimestamp("paid_at").toInstant()), customer);
  }

  @Transactional
  public Receipt pay(long customer, Checkout checkout) {
    // Lock the ticket so concurrent confirmations return the same receipt.
    var ticket = tickets.findForUpdate(checkout.ticketId())
        .filter(t -> t.getRequester().getId().equals(customer))
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    var paid = history(customer).stream().filter(r -> r.ticketId() == ticket.getId()).findFirst();
    if (paid.isPresent()) return paid.get();

    if (ticket.getStatus() == TicketStatus.CLOSED || ticket.getStatus() == TicketStatus.RESOLVED) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Ticket no longer active.");
    }
    var price = catalog.listActive().stream().filter(item -> "REPAIR".equals(item.getCode()))
        .map(item -> item.getBasePrice()).filter(amount -> amount.signum() > 0).findFirst()
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Service unavailable."));
    if (price.compareTo(checkout.quotedPrice()) != 0) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Review the updated price.");
    }
    if (checkout.method() == Method.DECLINED_CARD) {
      throw new ResponseStatusException(HttpStatus.PAYMENT_REQUIRED, "Test card declined.");
    }

    String reference = UUID.randomUUID().toString();
    Instant now = Instant.ofEpochMilli(System.currentTimeMillis());
    jdbc.update("""
        insert into diagnosis_payments (customer_id, ticket_id, reference_id, amount, method, paid_at)
        values (?, ?, ?, ?, ?, ?)
        """, customer, ticket.getId(), reference, price, checkout.method().name(), Timestamp.from(now));
    return new Receipt(ticket.getId(), reference, price, checkout.method(), now);
  }
}
