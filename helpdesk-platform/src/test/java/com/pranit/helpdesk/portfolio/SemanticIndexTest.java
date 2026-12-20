package com.pranit.helpdesk.portfolio;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.mock.env.MockEnvironment;

@ExtendWith(MockitoExtension.class)
class SemanticIndexTest {
  @Mock KafkaTemplate<String, String> kafka;
  @Mock SupportEmbeddings local;
  private SemanticIndex index;
  private JdbcTemplate jdbc;

  @BeforeEach
  void setUp() {
    var env = new MockEnvironment();
    env.setActiveProfiles("mysql-stream");
    when(local.available()).thenReturn(true);
    jdbc =
        new JdbcTemplate(
            new DriverManagerDataSource("jdbc:h2:mem:indexing;MODE=MySQL;DB_CLOSE_DELAY=-1"));
    jdbc.execute("drop all objects");
    jdbc.execute("create table incident_outbox(ticket_id bigint primary key)");
    jdbc.execute(
        "create table tickets(id bigint primary key, requester_id bigint, title varchar,"
            + " description varchar)");
    // Store the serialized vector as text. MySQL's native JSON type needs a separate integration
    // test.
    jdbc.execute("create table incident_vectors(ticket_id bigint primary key, embedding varchar)");
    index = new SemanticIndex(jdbc, null, kafka, local, env);
  }

  @Test
  void failedSendKeepsEventUntilKafkaAcknowledgesRetry() throws Exception {
    jdbc.update("insert into incident_outbox values(42)");
    when(kafka.send("helpdesk.investigation.ticket-created.v1", "42", "42"))
        .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("offline")))
        .thenReturn(CompletableFuture.completedFuture(null));
    assertThatThrownBy(index::relay).isInstanceOf(ExecutionException.class);
    assertThat(jdbc.queryForList("select ticket_id from incident_outbox", Long.class))
        .containsExactly(42L);
    index.relay();
    assertThat(jdbc.queryForList("select ticket_id from incident_outbox", Long.class)).isEmpty();
  }

  @Test
  void replayDoesNotRecomputeAndIdenticalVectorsCannotCrossOwners() {
    jdbc.update(
        "insert into tickets"
            + " values(1,7,'UPI','pending'),(2,7,'Payment','pending'),(3,8,'Other','pending')");
    float[] vector = new float[64];
    vector[0] = 1;
    when(local.vector("UPI pending")).thenReturn(vector);
    index.index("1");
    index.index("1");
    verify(local).vector("UPI pending");
    assertThat(index.similar(7, 1, 2)).isFalse();
    jdbc.update(
        "insert into incident_vectors values(2,?),(3,?)",
        Arrays.toString(vector),
        Arrays.toString(vector));
    assertThat(index.similar(7, 1, 2)).isTrue();
    assertThat(index.similar(7, 1, 3)).isFalse();
    assertThat(index.similar(8, 1, 3)).isFalse();
  }
}
