package com.pranit.helpdesk.portfolio;

import com.pranit.helpdesk.event.TicketEvent;
import com.pranit.helpdesk.event.TicketEventPublisher;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Profile("portfolio")
public class TicketJournal implements TicketEventPublisher {
  private final JdbcTemplate jdbc;

  public TicketJournal(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public record Entry(long id, String type, String actor, Instant occurredAt) {}

  @Value("${helpdesk.investigations.outbox:false}")
  private boolean outboxEnabled;

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void publish(TicketEvent event) {
    if (outboxEnabled && "TICKET_CREATED".equals(event.getType())) {
      jdbc.update("insert into incident_outbox(ticket_id) values (?)", event.getTicketId());
    }
    write(event.getTicketId(), event.getActorId(), event.getType(), event.getOccurredAt());
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void record(long ticket, long actor, String event) {
    write(ticket, actor, event, Instant.now());
  }

  private void write(long ticket, long actor, String event, Instant occurredAt) {
    jdbc.update(
        """
        insert into ticket_journal (ticket_id, actor_id, event_type, occurred_at)
        values (?, ?, ?, ?)
        """,
        ticket,
        actor,
        event,
        Timestamp.from(occurredAt));
  }

  public List<Entry> list(long ticketId, long customerId) {
    return jdbc.query(
        """
        select j.id, j.event_type, u.name as actor, j.occurred_at
        from ticket_journal j join tickets t on t.id = j.ticket_id
        join app_users u on u.id = j.actor_id
        where t.id = ? and t.requester_id = ?
        order by j.id desc
        """,
        (row, index) ->
            new Entry(
                row.getLong("id"),
                row.getString("event_type"),
                row.getString("actor"),
                row.getTimestamp("occurred_at").toInstant()),
        ticketId,
        customerId);
  }
}
