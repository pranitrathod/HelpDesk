package com.pranit.helpdesk.portfolio;

import static org.assertj.core.api.Assertions.assertThat;

import com.pranit.helpdesk.domain.AppUser;
import com.pranit.helpdesk.domain.Priority;
import com.pranit.helpdesk.domain.Role;
import com.pranit.helpdesk.dto.CreateTicketRequest;
import com.pranit.helpdesk.repository.TicketRepository;
import com.pranit.helpdesk.repository.UserRepository;
import com.pranit.helpdesk.service.TicketService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(
    properties = {
      "helpdesk.investigations.outbox=true",
      "spring.datasource.url=jdbc:h2:mem:journal;MODE=MySQL;DB_CLOSE_DELAY=-1"
    })
@ActiveProfiles("portfolio")
class TicketJournalTest {
  @Autowired TicketService service;
  @Autowired TicketRepository tickets;
  @Autowired UserRepository users;
  @Autowired TicketJournal journal;
  @Autowired JdbcTemplate jdbc;
  @Autowired TransactionTemplate transactions;

  @Test
  void ticketAndHistoryRollBackTogether() {
    var customer =
        users.save(new AppUser("Customer", "history@example.invalid", "demo", Role.USER));
    var request = new CreateTicketRequest();
    request.setTitle("Headphones disconnect");
    request.setDescription("Connection drops after charging.");
    request.setPriority(Priority.HIGH);

    Long ticketId =
        transactions.execute(
            transaction -> {
              var ticket = service.create(customer.getId(), request);
              assertThat(journal.list(ticket.getId(), customer.getId()))
                  .extracting(TicketJournal.Entry::type)
                  .containsExactly("TICKET_CREATED");
              assertThat(journal.list(ticket.getId(), -1L)).isEmpty();
              assertThat(pendingEvents(ticket.getId())).isOne();
              transaction.setRollbackOnly();
              return ticket.getId();
            });

    assertThat(pendingEvents(ticketId)).isZero();
    assertThat(tickets.existsById(ticketId)).isFalse();
    assertThat(
            jdbc.queryForObject(
                "select count(*) from ticket_journal where ticket_id = ?", Long.class, ticketId))
        .isZero();
  }

  private int pendingEvents(long ticketId) {
    return jdbc.queryForObject(
        "select count(*) from incident_outbox where ticket_id=?", Integer.class, ticketId);
  }
}
