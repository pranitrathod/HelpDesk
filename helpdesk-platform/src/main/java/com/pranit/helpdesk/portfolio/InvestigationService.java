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
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
@Profile("portfolio")
public class InvestigationService {
  private final TicketRepository ticketRepository;
  private final TicketJournal journal;
  private final TicketService tickets;
  private final KnowledgeBaseService articles;
  private final IncidentReviewRepository reviews;

  private final IncidentCorrelation correlation;
  private final InvestigationBriefService briefs;
  private final SupportEmbeddings embeddings;

  private List<Report> activeReports(List<Long> customers) {
    return ticketRepository.findVisibleTickets(customers).stream()
        .filter(
            ticket ->
                ticket.getStatus() != TicketStatus.RESOLVED
                    && ticket.getStatus() != TicketStatus.CLOSED)
        .map(ticket -> new Report(ticket.getRequester().getId(), TicketResponse.from(ticket)))
        .toList();
  }

  private record Evidence(Cluster cluster, ArticleResponse runbook, String revision) {}

  private List<Evidence> evidence(String scope, List<Report> reports) {
    var books =
        articles.listPublished().stream()
            .collect(Collectors.toMap(ArticleResponse::getSlug, book -> book));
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

  public Board board(String scope, List<Long> customers) {
    var reports = activeReports(customers);
    var linked = new HashSet<Long>();
    var incidents = new ArrayList<Incident>();
    for (var item : evidence(scope, reports)) {
      var cluster = item.cluster();
      cluster.reports().forEach(t -> linked.add(t.getId()));
      var state = reviews.find(scope, item.revision());
      var brief = briefs.retrieve(item.revision(), cluster.reports(), item.runbook());
      incidents.add(
          new Incident(
              item.revision(),
              cluster.reports(),
              item.runbook(),
              brief,
              state.decision(),
              state.finding(),
              cluster.customers()));
    }
    var separate =
        reports.stream()
            .map(Report::ticket)
            .filter(ticket -> !linked.contains(ticket.getId()))
            .toList();
    return new Board(incidents, separate, embeddings.available());
  }

  @Transactional
  public void review(String scope, List<Long> customers, long actor, Review review) {
    reviews.lockScope(scope);
    var reports = currentGroup(scope, customers, review.revision());
    reports.forEach(t -> journal.record(t.getId(), actor, "GROUP_" + review.decision()));
    reviews.save(scope, actor, review);
  }

  public record Resolution(
      @NotBlank String revision,
      @NotBlank @Size(max = 1000) String message,
      @Size(min = 2) @NotNull List<@NotNull Long> ticketIds) {}

  @Transactional
  public void resolve(String scope, List<Long> customers, long actor, Resolution resolution) {
    reviews.lockScope(scope);
    var ids = resolution.ticketIds().stream().distinct().sorted().toList();
    var conflict =
        new ResponseStatusException(
            HttpStatus.CONFLICT, "Refresh and accept the current group first.");
    if (ids.size() < 2) throw conflict;
    var state = reviews.find(scope, resolution.revision());
    if (!"ACCEPTED".equals(state.decision())) throw conflict;

    // Lock in a stable order, then recompute the group's revision from the locked tickets.
    var allowed = Set.copyOf(customers);
    for (long id : ids) {
      ticketRepository
          .findForUpdate(id)
          .filter(ticket -> ticket.getDuplicateOfId() == null)
          .filter(ticket -> allowed.contains(ticket.getRequester().getId()))
          .orElseThrow(() -> conflict);
    }
    var group = currentGroup(scope, customers, resolution.revision());
    var members = group.stream().map(TicketResponse::getId).collect(Collectors.toSet());
    if (!members.containsAll(ids)) throw conflict;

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

  public record Brief(String hypothesis, String nextCheck, List<String> sources) {}

  public record Incident(
      String revision,
      List<TicketResponse> reports,
      ArticleResponse runbook,
      Brief brief,
      String decision,
      String finding,
      long customerCount) {}

  public record Board(
      List<Incident> incidents, List<TicketResponse> separate, boolean groupingAvailable) {}

  public record Review(
      @NotBlank String revision,
      @NotNull @Pattern(regexp = "ACCEPTED|REJECTED") String decision,
      @NotNull @Size(max = 1000) String finding) {}
}
