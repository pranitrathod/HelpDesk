package com.pranit.helpdesk.portfolio;

import com.pranit.helpdesk.dto.CreateTicketRequest;
import com.pranit.helpdesk.dto.TicketResponse;
import com.pranit.helpdesk.repository.TicketRepository;
import com.pranit.helpdesk.repository.UserRepository;
import com.pranit.helpdesk.service.TicketService;
import java.util.Objects;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Profile("portfolio")
public class RetrySafeTicketCreator {
  private final JdbcTemplate jdbc;
  private final UserRepository users;
  private final TicketRepository rows;
  private final TicketService tickets;

  public RetrySafeTicketCreator(
      JdbcTemplate jdbc, UserRepository users, TicketRepository rows, TicketService tickets) {
    this.jdbc = jdbc;
    this.users = users;
    this.rows = rows;
    this.tickets = tickets;
  }

  @Transactional
  public TicketResponse create(Long requester, String key, CreateTicketRequest request) {
    if (key != null && !key.matches("[A-Za-z0-9_-]{1,80}")) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid idempotency key.");
    }
    // Serialize requests for one customer, not the entire application.
    users.findForUpdate(requester).orElseThrow();
    if (key != null) {
      var matches =
          jdbc.queryForList(
              "select ticket_id from ticket_requests where requester_id = ? and request_key = ?",
              Long.class,
              requester,
              key);
      if (!matches.isEmpty()) {
        var existing = tickets.get(matches.get(0));
        if (!Objects.equals(existing.getTitle(), request.getTitle())
            || !Objects.equals(existing.getDescription(), request.getDescription())
            || existing.getPriority() != request.getPriority()) {
          throw new ResponseStatusException(
              HttpStatus.CONFLICT, "Idempotency key already used for another request.");
        }
        return existing;
      }
    }
    if (rows.countByRequesterIdAndDuplicateOfIdIsNull(requester) >= 12) {
      throw new ResponseStatusException(
          HttpStatus.TOO_MANY_REQUESTS, "Account ticket limit reached.");
    }
    request.setLatitude(null);
    request.setLongitude(null);
    request.setAddress(null);
    var ticket = tickets.create(requester, request);
    if (key != null) {
      jdbc.update(
          "insert into ticket_requests(requester_id, request_key, ticket_id) values (?, ?, ?)",
          requester,
          key,
          ticket.getId());
    }
    return ticket;
  }
}
