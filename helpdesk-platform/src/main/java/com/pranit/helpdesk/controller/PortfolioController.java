package com.pranit.helpdesk.controller;

import com.pranit.helpdesk.domain.*;
import com.pranit.helpdesk.dto.*;
import com.pranit.helpdesk.repository.UserRepository;
import com.pranit.helpdesk.service.*;
import com.pranit.helpdesk.portfolio.TicketJournal;
import com.pranit.helpdesk.repository.TicketRepository;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/demo")
@Profile("portfolio")
public class PortfolioController {
  private final TicketService tickets;
  private final UserRepository users;
  private final ServiceCatalogService catalog;
  private final KnowledgeBaseService articles;

  private final TicketJournal journal;
  private final com.pranit.helpdesk.portfolio.RetrySafeTicketCreator creator;
  private final TicketRepository ticketRows;

  public PortfolioController(TicketService tickets, UserRepository users, ServiceCatalogService catalog, KnowledgeBaseService articles,
      TicketJournal journal, TicketRepository ticketRows, com.pranit.helpdesk.portfolio.RetrySafeTicketCreator creator) {
    this.journal = journal;
    this.creator = creator;
    this.ticketRows = ticketRows;
    this.tickets = tickets;
    this.users = users;
    this.catalog = catalog;
    this.articles = articles;
  }

  record Viewer(Long customer, Long agent) {}

  record Bootstrap(String role, String csrfToken, List<TicketResponse> tickets, List<CatalogItemResponse> catalog, List<ArticleResponse> articles) {}

  private synchronized Viewer viewer(HttpSession session) {
    var existing = (Viewer) session.getAttribute("portfolioViewer");
    if (existing != null) {
      return existing;
    }
    if (users.count() >= 200) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Demo capacity reached; please revisit after a restart.");
    }
    String tag = UUID.randomUUID().toString();
    var customer = users.save(new AppUser("Demo customer", tag+"@example.invalid", "not-a-login", Role.USER));
    var agent = users.save(new AppUser("Demo support agent", "agent-"+tag+"@example.invalid", "not-a-login", Role.AGENT));
    var viewer = new Viewer(customer.getId(), agent.getId());
    session.setAttribute("portfolioViewer", viewer);
    seed(viewer, "Wireless headphones not charging", "Charging indicator remains off after trying another cable.", Priority.HIGH, TicketStatus.OPEN);
    seed(viewer, "Replacement request for damaged keyboard", "Packaging was damaged and two keys are unresponsive.", Priority.MEDIUM, TicketStatus.IN_PROGRESS);
    seed(viewer, "Warranty eligibility for a monitor", "Confirm warranty coverage for a display issue.", Priority.LOW, TicketStatus.RESOLVED);
    return viewer;
  }

  private void seed(Viewer viewer, String title, String description, Priority priority, TicketStatus status) {
    var request = new CreateTicketRequest();
    request.setTitle(title);
    request.setDescription(description);
    request.setPriority(priority);
    var ticket = tickets.create(viewer.customer(), request);
    if (status != TicketStatus.OPEN) {
      var assignment = new AssignTicketRequest();
      assignment.setAgentId(viewer.agent());
      tickets.assign(ticket.getId(), assignment, viewer.agent());
      if (status != TicketStatus.IN_PROGRESS) {
        var update = new UpdateStatusRequest();
        update.setStatus(status);
        tickets.updateStatus(ticket.getId(), update, viewer.agent());
      }
    }
  }

  private Viewer owned(HttpSession session, Long id) {
    var viewer = viewer(session);
    if (!ticketRows.existsByIdAndRequesterId(id, viewer.customer())) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket not found in this demo session.");
    }
    return viewer;
  }

  @GetMapping("/tickets/{id}/history")
  public List<TicketJournal.Entry> history(HttpSession session, @PathVariable Long id) {
    var viewer = owned(session, id);
    return journal.list(id, viewer.customer());
  }

  @GetMapping("/bootstrap")

  public Bootstrap bootstrap(HttpSession session, CsrfToken csrf, java.security.Principal principal) {
    var viewer = viewer(session);
    return new Bootstrap(principal.getName(), csrf.getToken(), tickets.list(viewer.customer()), catalog.listActive(), articles.listPublished());
  }

  @PostMapping("/tickets")
  @ResponseStatus(HttpStatus.CREATED)

  public TicketResponse create(HttpSession session, @Valid @RequestBody CreateTicketRequest request,
      @RequestHeader(value = "Idempotency-Key", required = false) String key) {
    var viewer = viewer(session);
    return creator.create(viewer.customer(), key, request);
  }

  @PatchMapping("/tickets/{id}/assign")

  public TicketResponse assign(HttpSession session, @PathVariable Long id) {
    var viewer = owned(session, id);
    var request = new AssignTicketRequest();
    request.setAgentId(viewer.agent());
    return tickets.assign(id, request, viewer.agent());
  }

  @PatchMapping("/tickets/{id}/status")

  public TicketResponse status(HttpSession session, @PathVariable Long id, @Valid @RequestBody UpdateStatusRequest request) {
    var viewer = owned(session, id);
    return tickets.updateStatus(id, request, viewer.agent());
  }

  @GetMapping("/tickets/{id}/comments")

  public List<CommentResponse> comments(HttpSession session, @PathVariable Long id) {
    owned(session, id);
    return tickets.comments(id);
  }

  @PostMapping("/tickets/{id}/comments")

  public synchronized CommentResponse comment(HttpSession session, @PathVariable Long id, @Valid @RequestBody AddCommentRequest request, java.security.Principal principal) {
    var viewer = owned(session, id);
    if (tickets.comments(id).size() >= 20) {
      throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Demo comment limit reached.");
    }
    return tickets.addComment(id, request, "customer".equals(principal.getName()) ? viewer.customer() : viewer.agent());
  }
}
