package com.pranit.helpdesk.portfolio;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pranit.helpdesk.dto.ArticleResponse;
import com.pranit.helpdesk.dto.TicketResponse;
import com.pranit.helpdesk.repository.UserRepository;
import com.pranit.helpdesk.service.KnowledgeBaseService;
import com.pranit.helpdesk.service.TicketService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Profile("portfolio")
public class InvestigationService {
  private final TicketService tickets;
  private final UserRepository users;
  private final KnowledgeBaseService articles;
  private final JdbcTemplate jdbc;
  private final ObjectProvider<SemanticIndex> index;
  private final ObjectMapper json;
  private final IncidentBriefs briefs;

  public InvestigationService(
      UserRepository users,
      TicketService tickets,
      KnowledgeBaseService articles,
      JdbcTemplate jdbc,
      ObjectProvider<SemanticIndex> index,
      ObjectMapper json,
      IncidentBriefs briefs) {
    this.users = users;
    this.tickets = tickets;
    this.articles = articles;
    this.jdbc = jdbc;
    this.index = index;
    this.json = json;
    this.briefs = briefs;
  }

  public Board board(long owner) {
    var reports = tickets.list(owner);
    var runbook = runbook();
    var linkedIds = new HashSet<Long>();
    var incidents = new ArrayList<Incident>();
    for (var group : groups(owner, reports)) {
      group.forEach(ticket -> linkedIds.add(ticket.getId()));
      String revision = revision(owner, group, runbook);
      var review = readReview(owner, revision);
      var result = briefs.load(revision, group, runbook);
      incidents.add(
          new Incident(
              revision,
              group,
              runbook,
              result.brief(),
              result.cache(),
              review.decision(),
              review.finding()));
    }
    var separate = reports.stream().filter(ticket -> !linkedIds.contains(ticket.getId())).toList();
    var semantic = index.getIfAvailable();
    String method =
        semantic == null
            ? "Workflow and time window"
            : "Workflow, time window and " + semantic.method();
    return new Board(incidents, separate, method);
  }

  private ReviewState readReview(long owner, String revision) {
    var reviews =
        jdbc.query(
            "select decision, finding from incident_reviews where owner_id=? and revision=?",
            (row, number) -> new ReviewState(row.getString("decision"), row.getString("finding")),
            owner,
            revision);
    return reviews.isEmpty() ? new ReviewState("PROPOSED", "") : reviews.get(0);
  }

  private String revision(long owner, List<TicketResponse> group, ArticleResponse book) {
    try {
      String data =
          this.json.writeValueAsString(
              List.of(owner, group, book.getContent(), book.getUpdatedAt(), briefs.hasChatModel()));
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(data.getBytes(StandardCharsets.UTF_8)));
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  private List<List<TicketResponse>> groups(long owner, List<TicketResponse> reports) {
    SemanticIndex semantic = this.index.getIfAvailable();
    return IncidentCorrelation.groups(
        reports, (a, b) -> semantic == null || semantic.similar(owner, a.getId(), b.getId()));
  }

  private ArticleResponse runbook() {
    return this.articles.listPublished().stream()
        .filter(a -> a.getSlug().equals("payment-callbacks"))
        .findFirst()
        .orElseThrow();
  }

  @Transactional
  public void review(long owner, Review review) {
    boolean validDecision =
        "ACCEPTED".equals(review.decision()) || "REJECTED".equals(review.decision());
    if (!validDecision || review.finding() == null || review.finding().length() > 1000) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Choose a decision and use at most 1000 characters.");
    }
    // Serialize reviews with ticket creation for this owner.
    users.findForUpdate(owner).orElseThrow();
    List<List<TicketResponse>> groups = this.groups(owner, this.tickets.list(owner));
    ArticleResponse book = this.runbook();
    if (groups.stream()
        .noneMatch(group -> this.revision(owner, group, book).equals(review.revision()))) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Evidence changed. Refresh the investigation.");
    }
    saveReview(owner, review);
  }

  private void saveReview(long owner, Review review) {
    int updated =
        this.jdbc.update(
            "update incident_reviews set decision=?, finding=? where owner_id=? and revision=?",
            review.decision(),
            review.finding(),
            owner,
            review.revision());
    if (updated == 0) {
      this.jdbc.update(
          "insert into incident_reviews(owner_id,revision,decision,finding) values(?,?,?,?)",
          owner,
          review.revision(),
          review.decision(),
          review.finding());
    }
  }

  private record ReviewState(String decision, String finding) {}

  public record Brief(String hypothesis, String nextCheck, List<String> sources, String mode) {}

  public record Incident(
      String revision,
      List<TicketResponse> reports,
      ArticleResponse runbook,
      Brief brief,
      String cache,
      String decision,
      String finding) {}

  public record Board(List<Incident> incidents, List<TicketResponse> separate, String retrieval) {}

  public record Review(String revision, String decision, String finding) {}
}
