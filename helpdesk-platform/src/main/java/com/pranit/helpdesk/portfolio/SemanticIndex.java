package com.pranit.helpdesk.portfolio;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.util.backoff.FixedBackOff;

@Component
@EnableScheduling
@Profile({"investigator", "mysql-stream"})
public class SemanticIndex {
  private static final String TOPIC = "helpdesk.investigation.ticket-created.v1";
  private final JdbcTemplate jdbc;
  private final EmbeddingModel embeddings;
  private final SupportEmbeddings local;
  private final boolean mysql;
  private final KafkaTemplate<String, String> kafka;

  public SemanticIndex(
      JdbcTemplate jdbc,
      ObjectProvider<EmbeddingModel> embeddings,
      KafkaTemplate<String, String> kafka,
      SupportEmbeddings local,
      Environment environment) {
    this.jdbc = jdbc;
    this.mysql = environment.matchesProfiles("mysql-stream");
    this.local = local;
    if (mysql && !local.available())
      throw new IllegalStateException("mysql-stream requires Potion");
    this.embeddings = mysql ? null : embeddings.getObject();
    this.kafka = kafka;
  }

  @Bean
  NewTopic investigationTopic() {
    return TopicBuilder.name(TOPIC).partitions(1).replicas(1).build();
  }

  @Bean
  DefaultErrorHandler retryIndexing() {
    return new DefaultErrorHandler(new FixedBackOff(5000L, Long.MAX_VALUE));
  }

  @Scheduled(fixedDelay = 2000L)
  public void relay() throws Exception {
    var pending =
        jdbc.queryForList(
            "select ticket_id from incident_outbox order by ticket_id limit 32", Long.class);
    for (Long id : pending) {
      String ticketId = id.toString();
      // Keep the row for retry if Kafka fails or the acknowledgement times out.
      kafka.send(TOPIC, ticketId, ticketId).get(5, TimeUnit.SECONDS);
      jdbc.update("delete from incident_outbox where ticket_id=?", id);
    }
  }

  @KafkaListener(topics = TOPIC, groupId = "helpdesk-investigation-v1")
  public void index(String message) {
    long id = Long.parseLong(message);
    if (this.jdbc.queryForObject(
            "select count(*) from incident_vectors where ticket_id=?", Integer.class, id)
        > 0) {
      return;
    }
    List<String> texts =
        this.jdbc.queryForList(
            "select concat(title, ' ', description) from tickets where id=?", String.class, id);
    if (texts.isEmpty()) {
      return;
    }
    if (mysql) {
      String vector = Arrays.toString(local.vector(texts.get(0)));
      jdbc.update(
          "insert into incident_vectors(ticket_id, embedding) values (?, ?) on duplicate key update"
              + " ticket_id=ticket_id",
          id,
          vector);
      return;
    }
    float[] vector = this.embeddings.embed(texts.get(0));
    this.jdbc.update(
        "insert into incident_vectors(ticket_id, embedding) values (?, cast(? as vector)) on"
            + " conflict do nothing",
        id,
        Arrays.toString(vector));
  }

  boolean similar(long owner, long first, long second) {
    if (mysql) {
      var rows =
          jdbc.queryForList(
              """
              select v.embedding from incident_vectors v join tickets t on t.id=v.ticket_id
              where t.requester_id=? and v.ticket_id in (?,?)
              """,
              String.class,
              owner,
              first,
              second);
      if (rows.size() != 2) return false;
      return cosine(rows.get(0), rows.get(1)) >= 0.35;
    }
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            """
            select exists (
              select 1 from incident_vectors a
              join tickets ta on ta.id = a.ticket_id
              cross join incident_vectors b
              join tickets tb on tb.id = b.ticket_id
              where ta.requester_id = ? and tb.requester_id = ?
                and a.ticket_id = ? and b.ticket_id = ?
                and (a.embedding <=> b.embedding) <= 0.65
            )
            """,
            Boolean.class,
            owner,
            owner,
            first,
            second));
  }

  String method() {
    return mysql ? "Kafka · Potion similarity" : "pgvector similarity";
  }

  // Potion returns normalized vectors, so their dot product is cosine similarity.
  static double cosine(String left, String right) {
    var a = left.substring(1, left.length() - 1).split(",");
    var b = right.substring(1, right.length() - 1).split(",");
    if (a.length != 64 || b.length != 64)
      throw new IllegalArgumentException("Invalid embedding size");
    double sum = 0;
    for (int i = 0; i < a.length; i++) sum += Double.parseDouble(a[i]) * Double.parseDouble(b[i]);
    return sum;
  }
}
