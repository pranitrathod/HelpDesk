package com.pranit.helpdesk.portfolio;

import com.pranit.helpdesk.domain.TicketStatus;
import com.pranit.helpdesk.dto.AddCommentRequest;
import com.pranit.helpdesk.dto.ArticleResponse;
import com.pranit.helpdesk.dto.TicketResponse;
import com.pranit.helpdesk.dto.UpdateStatusRequest;
import com.pranit.helpdesk.portfolio.IncidentCorrelation.Cluster;
import com.pranit.helpdesk.portfolio.IncidentCorrelation.Report;
import com.pranit.helpdesk.repository.TicketRepository;
import com.pranit.helpdesk.service.KnowledgeBaseService;
import com.pranit.helpdesk.service.TicketService;
import jakarta.validation.constraints.*;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
@Profile("portfolio")
public class InvestigationService {
  private final TicketRepository rows;
  private final TicketJournal journal;
  private final TicketService tickets;
  private final KnowledgeBaseService articles;
  private final JdbcTemplate jdbc;

  private final IncidentCorrelation correlation;
  private final InvestigationBriefService briefs;
  private final SupportEmbeddings embeddings;

  private List<Report> activeReports(List<Long> customers) {
    return customers.stream()
        .flatMap(id -> tickets.list(id).stream().map(ticket -> new Report(id, ticket)))
        .filter(
            report ->
                report.ticket().getStatus() != TicketStatus.RESOLVED
                    && report.ticket().getStatus() != TicketStatus.CLOSED)
        .toList();
  }

  private record Evidence(Cluster cluster, ArticleResponse runbook, String revision) {}

  private List<Evidence> evidence(String scope, List<Report> reports) {
    var books =
        articles.listPublished().stream()
            .collect(java.util.stream.Collectors.toMap(ArticleResponse::getSlug, book -> book));
    var result = new ArrayList<Evidence>();
    for (var cluster : correlation.groups(reports)) {
      var book = books.get(cluster.topic().runbook);
      if (book != null) {
        result.add(new Evidence(cluster, book, briefs.revision(scope, cluster.reports(), book)));
      }
    }
    return result;
  }

  private List<TicketResponse> currentGroup(String scope, List<Long> customers, String revision) {
    return evidence(scope, activeReports(customers)).stream()
        .filter(item -> item.revision().equals(revision))
        .map(item -> item.cluster().reports())
        .findFirst()
        .orElseThrow(
            () ->
                new ResponseStatusException(
                    HttpStatus.CONFLICT, "Evidence changed. Refresh the investigation."));
  }

  private ReviewState reviewState(String scope, String revision) {
    return jdbc
        .query(
            "select decision, finding from incident_reviews where scope=? and revision=?",
            (rs, i) -> new ReviewState(rs.getString(1), rs.getString(2)),
            scope,
            revision)
        .stream()
        .findFirst()
        .orElse(new ReviewState("PROPOSED", ""));
  }

  public Board board(String scope, List<Long> customers) {
    var reports = activeReports(customers);
    var linked = new HashSet<Long>();
    var incidents = new ArrayList<Incident>();
    for (var item : evidence(scope, reports)) {
      var cluster = item.cluster();
      cluster.reports().forEach(t -> linked.add(t.getId()));
      var state = reviewState(scope, item.revision());
      var result = briefs.retrieve(item.revision(), cluster.reports(), item.runbook());
      incidents.add(
          new Incident(
              item.revision(),
              cluster.reports(),
              item.runbook(),
              result.brief(),
              result.cache(),
              state.decision(),
              state.finding(),
              cluster.customers(),
              cluster.similarity(),
              cluster.topic().threshold));
    }
    var separate =
        reports.stream()
            .map(Report::ticket)
            .filter(ticket -> !linked.contains(ticket.getId()))
            .toList();
    return new Board(
        incidents,
        separate,
        embeddings.available()
            ? "Potion embeddings · cosine similarity"
            : "Semantic matching unavailable. Review tickets individually.");
  }

  @Transactional
  public void review(String scope, List<Long> customers, long actor, Review review) {
    if (!"ACCEPTED".equals(review.decision()) && !"REJECTED".equals(review.decision())
        || review.finding() == null
        || review.finding().length() > 1000) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Choose a decision and use at most 1000 characters.");
    }
    lockScope(scope);
    var reports = currentGroup(scope, customers, review.revision());
    reports.forEach(t -> journal.record(t.getId(), actor, "GROUP_" + review.decision()));
    int updated =
        this.jdbc.update(
            "update incident_reviews set decision=?, finding=?, reviewed_by=?,"
                + " reviewed_at=CURRENT_TIMESTAMP where scope=? and revision=?",
            new Object[] {review.decision(), review.finding(), actor, scope, review.revision()});
    if (updated == 0) {
      this.jdbc.update(
          "insert into incident_reviews(scope,revision,decision,finding,reviewed_by,reviewed_at)"
              + " values(?,?,?,?,?,CURRENT_TIMESTAMP)",
          new Object[] {scope, review.revision(), review.decision(), review.finding(), actor});
    }
  }

  public record Resolution(
      @NotBlank String revision,
      @NotBlank @Size(max = 1000) String message,
      @Size(min = 2) @NotNull List<@NotNull Long> ticketIds) {}

  @Transactional
  public void resolve(String scope, List<Long> customers, long actor, Resolution resolution) {
    lockScope(scope);
    var ids = resolution.ticketIds().stream().distinct().sorted().toList();
    var conflict =
        new ResponseStatusException(
            HttpStatus.CONFLICT, "Refresh and accept the current group first.");
    if (ids.size() < 2) throw conflict;
    var accepted =
        jdbc.queryForList(
            """
select revision from incident_reviews where scope=? and revision=? and decision='ACCEPTED'
""",
            String.class,
            scope,
            resolution.revision());
    if (accepted.isEmpty()) throw conflict;
    for (long id : ids) {
      if (customers.stream()
          .noneMatch(c -> rows.existsByIdAndRequesterIdAndDuplicateOfIdIsNull(id, c)))
        throw conflict;
      rows.findForUpdate(id).orElseThrow(() -> conflict);
    }
    var group = currentGroup(scope, customers, resolution.revision());
    if (!group.stream().map(TicketResponse::getId).toList().containsAll(ids)) throw conflict;

    var comment = new AddCommentRequest();
    comment.setMessage(resolution.message().strip());
    var update = new UpdateStatusRequest();
    update.setStatus(TicketStatus.RESOLVED);
    for (long id : ids) {
      tickets.addComment(id, comment, actor);
      tickets.updateStatus(id, update, actor);
      journal.record(id, actor, "GROUP_RESOLVED");
    }
  }

  private void lockScope(String scope) {
    jdbc.queryForObject(
        "select scope from support_scopes where scope=? for update", String.class, scope);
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
      String finding,
      long customerCount,
      double similarity,
      double threshold) {}

  public record Board(List<Incident> incidents, List<TicketResponse> separate, String retrieval) {}

  public record Review(String revision, String decision, String finding) {}
}
