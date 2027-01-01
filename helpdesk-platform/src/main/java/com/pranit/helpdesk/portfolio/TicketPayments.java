package com.pranit.helpdesk.portfolio;

import com.pranit.helpdesk.domain.Ticket;
import com.pranit.helpdesk.domain.TicketStatus;
import com.pranit.helpdesk.repository.TicketRepository;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Profile("portfolio")
@RequiredArgsConstructor
public class TicketPayments {
  private final TicketRepository tickets;
  private final TicketJournal journal;
  private final JdbcTemplate jdbc;
  private final NamedParameterJdbcTemplate namedJdbc;

  public enum Method {
    UPI,
    CARD,
    DECLINED_CARD
  }

  public record Checkout(
      @NotNull @Positive Long ticketId,
      @NotNull Method method,
      @NotNull @Positive BigDecimal quotedPrice) {}

  public record Request(
      @NotBlank @Size(max = 100) String reason,
      @NotNull @Positive @Digits(integer = 6, fraction = 2) BigDecimal amount) {}

  public record Charge(
      long ticketId,
      String reason,
      BigDecimal amount,
      String reference,
      String method,
      Instant paidAt,
      boolean hasProof) {}

  private static final String CHARGES =
      """
      select c.ticket_id, c.reason, c.amount, c.reference_id, c.method, c.paid_at,
             c.proof is not null as attached
      from ticket_charges c join tickets t on t.id = c.ticket_id
      where t.duplicate_of_id is null and t.requester_id = c.customer_id
      """;

  private static final RowMapper<Charge> TO_CHARGE =
      (row, index) -> {
        Timestamp paid = row.getTimestamp("paid_at");
        return new Charge(
            row.getLong("ticket_id"),
            row.getString("reason"),
            row.getBigDecimal("amount"),
            row.getString("reference_id"),
            row.getString("method"),
            paid == null ? null : paid.toInstant(),
            row.getBoolean("attached"));
      };

  public List<Charge> charges(long customer) {
    return chargesForCustomers(List.of(customer));
  }

  public List<Charge> chargesForCustomers(List<Long> customers) {
    if (customers.isEmpty()) return List.of();
    return namedJdbc.query(
        CHARGES
            + """
            and c.customer_id in (:customers)
            order by c.paid_at desc, c.ticket_id desc
            """,
        Map.of("customers", customers),
        TO_CHARGE);
  }

  private Ticket lock(long customer, long id) {
    return tickets
        .findForUpdate(id)
        .filter(t -> t.getRequester().getId().equals(customer) && t.getDuplicateOfId() == null)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
  }

  private void requireActive(Ticket ticket) {
    if (ticket.getStatus() == TicketStatus.CLOSED || ticket.getStatus() == TicketStatus.RESOLVED)
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Ticket no longer active.");
  }

  @Transactional
  public void request(long customer, long id, long admin, Request request) {
    requireActive(lock(customer, id));
    jdbc.update(
        "insert into ticket_charges(ticket_id,customer_id,reason,amount) values(?,?,?,?)",
        id,
        customer,
        request.reason().strip(),
        request.amount());
    journal.record(id, admin, "PAYMENT_REQUESTED");
  }

  public Charge find(long customer, long id) {
    return jdbc
        .query(CHARGES + "and c.customer_id = ? and c.ticket_id = ?", TO_CHARGE, customer, id)
        .stream()
        .findFirst()
        .orElseThrow(
            () -> new ResponseStatusException(HttpStatus.CONFLICT, "No payment requested."));
  }

  @Transactional
  public Charge pay(long customer, Checkout checkout) {
    var ticket = lock(customer, checkout.ticketId());
    var charge = find(customer, ticket.getId());
    if (charge.paidAt() != null) return charge;
    requireActive(ticket);
    if (charge.amount().compareTo(checkout.quotedPrice()) != 0)
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Review the requested amount.");
    if (checkout.method() == Method.DECLINED_CARD)
      throw new ResponseStatusException(HttpStatus.PAYMENT_REQUIRED, "Test card declined.");
    jdbc.update(
        "update ticket_charges set reference_id=?, method=?, paid_at=? where ticket_id=?",
        UUID.randomUUID().toString(),
        checkout.method().name(),
        Timestamp.from(Instant.now()),
        ticket.getId());
    journal.record(ticket.getId(), customer, "PAYMENT_COMPLETED");
    return find(customer, ticket.getId());
  }

  @Transactional
  public void attach(long customer, long id, byte[] pdf) {
    lock(customer, id);
    if (jdbc.update(
            "update ticket_charges set proof=? where customer_id=? and ticket_id=? and proof is"
                + " null",
            pdf,
            customer,
            id)
        != 1)
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "A receipt is already attached or no charge exists.");
    journal.record(id, customer, "RECEIPT_ATTACHED");
  }

  public byte[] proof(long customer, long id) {
    return jdbc
        .queryForList(
            "select proof from ticket_charges where customer_id=? and ticket_id=? and proof is not"
                + " null",
            byte[].class,
            customer,
            id)
        .stream()
        .findFirst()
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
  }
}
