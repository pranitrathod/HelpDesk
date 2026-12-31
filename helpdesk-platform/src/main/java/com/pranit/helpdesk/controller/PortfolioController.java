package com.pranit.helpdesk.controller;

import com.pranit.helpdesk.domain.*;
import com.pranit.helpdesk.dto.*;
import com.pranit.helpdesk.repository.UserRepository;
import com.pranit.helpdesk.service.*;
import com.pranit.helpdesk.portfolio.TicketJournal;
import com.pranit.helpdesk.portfolio.DiagnosisPayments;
import com.pranit.helpdesk.portfolio.TicketAssistant;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import com.pranit.helpdesk.portfolio.InvestigationService;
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
@RequiredArgsConstructor
public class PortfolioController {
  private final TicketService tickets;
  private final UserRepository users;
  private final ServiceCatalogService catalog;
  private final KnowledgeBaseService articles;

  private final InvestigationService investigations;
  private final TicketJournal journal;
  private final com.pranit.helpdesk.portfolio.RetrySafeTicketCreator creator;
  private final TicketRepository ticketRows;

  private final DiagnosisPayments payments;
  private final TicketAssistant assistant;

  @GetMapping("/payments")
  public List<DiagnosisPayments.Receipt> receipts(HttpSession session) {
    return payments.history(viewer(session).customer());
  }

  @PostMapping("/payments")
  public DiagnosisPayments.Receipt pay(HttpSession session, @Valid @RequestBody DiagnosisPayments.Checkout checkout) {
    return payments.pay(viewer(session).customer(), checkout);
  }

  record DraftRequest(@NotBlank @Size(max = 4000) String description) {}

  @PostMapping("/draft")
  public TicketAssistant.Draft draft(@Valid @RequestBody DraftRequest request) {
    return assistant.improve(request.description());
  }

  record Report(@NotBlank @Size(max = 200) String title, @NotBlank @Size(max = 4000) String description) {}

  record Viewer(Long customer, Long agent, Long admin) {
    Long actor(java.security.Principal principal) {
      return switch (principal.getName()) {
        case "customer" -> customer;
        case "admin" -> admin;
        case "agent" -> agent;
        default -> throw new ResponseStatusException(HttpStatus.FORBIDDEN);
      };
    }
  }

  record Bootstrap(String role, String csrfToken, List<TicketResponse> tickets, List<CatalogItemResponse> catalog, List<ArticleResponse> articles) {}

  // Demo logins are public. Keep unrelated browsers in separate workspaces.
  private final Map<String, Viewer> workspaces = new HashMap<>();

  private Viewer viewer(HttpSession session) {
    var viewer = (Viewer) session.getAttribute("portfolioViewer");
    if (viewer == null) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Reload the workspace first.");
    }
    return viewer;
  }

  private synchronized Viewer openWorkspace(HttpSession session, String key,
      jakarta.servlet.http.HttpServletRequest request, jakarta.servlet.http.HttpServletResponse response) {
    var existing = (Viewer) session.getAttribute("portfolioViewer");
    if (existing != null) {
      return existing;
    }
    if (key != null && workspaces.containsKey(key)) {
      Viewer workspace = workspaces.get(key);
      session.setAttribute("portfolioViewer", workspace);
      return workspace;
    }
    if (workspaces.size() >= 100) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Demo capacity reached; please revisit after a restart.");
    }
    String tag = UUID.randomUUID().toString();
    var customer = users.save(new AppUser("Demo customer", tag+"@example.invalid", "not-a-login", Role.USER));
    var agent = users.save(new AppUser("Demo support agent", "agent-"+tag+"@example.invalid", "not-a-login", Role.AGENT));
    var admin = users.save(new AppUser("Demo admin", "admin-"+tag+"@example.invalid", "not-a-login", Role.ADMIN));
    var viewer = new Viewer(customer.getId(), agent.getId(), admin.getId());
    seed(viewer, "Wireless headphones not charging", "Charging indicator remains off after trying another cable.", Priority.HIGH, TicketStatus.OPEN);
    seed(viewer, "Replacement request for damaged keyboard", "Packaging was damaged and two keys are unresponsive.", Priority.MEDIUM, TicketStatus.IN_PROGRESS);
    seed(viewer, "Warranty eligibility for a monitor", "Confirm warranty coverage for a display issue.", Priority.LOW, TicketStatus.RESOLVED);
    seed(viewer, "Money left my account", "UPI debit succeeded on Android but the order is pending.", Priority.HIGH, TicketStatus.OPEN);
    seed(viewer, "Paid twice at checkout", "The web checkout kept spinning after I approved the UPI payment.", Priority.HIGH, TicketStatus.OPEN);
    seed(viewer, "No order confirmation", "UPI payment succeeded on Android. My order is missing.", Priority.HIGH, TicketStatus.OPEN);
    seed(viewer, "My refund is still pending", "The returned order was collected but the refund has not appeared.", Priority.MEDIUM, TicketStatus.OPEN);
    String workspaceKey = UUID.randomUUID().toString();
    workspaces.put(workspaceKey, viewer);
    session.setAttribute("portfolioViewer", viewer);
    var cookie = org.springframework.http.ResponseCookie.from("HD_WORKSPACE", workspaceKey)
        .httpOnly(true).secure(request.isSecure()).sameSite("Strict")
        .path("/").maxAge(java.time.Duration.ofDays(30)).build();
    response.addHeader("Set-Cookie", cookie.toString());
    return viewer;
  }

  @GetMapping("/investigations")
  public InvestigationService.Board investigations(HttpSession session) {
    return investigations.board(viewer(session).customer());
  }

  @PostMapping("/investigations/review")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void review(HttpSession session, @RequestBody InvestigationService.Review review) {
    investigations.review(viewer(session).customer(), review);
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
      tickets.assign(ticket.getId(), assignment, viewer.admin());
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
    return journal.list(id, viewer.customer(), viewer.admin());
  }

  @GetMapping("/bootstrap")

  public Bootstrap bootstrap(HttpSession session, CsrfToken csrf, java.security.Principal principal,
      @CookieValue(value = "HD_WORKSPACE", required = false) String key,
      jakarta.servlet.http.HttpServletRequest request, jakarta.servlet.http.HttpServletResponse response) {
    var viewer = openWorkspace(session, key, request, response);
    return new Bootstrap(principal.getName(), csrf.getToken(), tickets.list(viewer.customer()), catalog.listActive(), articles.listPublished());
  }

  @PostMapping("/tickets")
  @ResponseStatus(HttpStatus.CREATED)

  public TicketResponse create(HttpSession session, @Valid @RequestBody Report report,
      @RequestHeader(value = "Idempotency-Key", required = false) String key) {
    var viewer = viewer(session);
    var request = new CreateTicketRequest();
    request.setTitle(report.title());
    request.setDescription(report.description());
    request.setPriority(assistant.priority(report.title(), report.description()));
    return creator.create(viewer.customer(), key, request);
  }

  @PatchMapping("/tickets/{id}/assign")

  public TicketResponse assign(HttpSession session, @PathVariable Long id) {
    var viewer = owned(session, id);
    var request = new AssignTicketRequest();
    request.setAgentId(viewer.agent());
    return tickets.assign(id, request, viewer.admin());
  }

  @PatchMapping("/tickets/{id}/status")

  public TicketResponse status(HttpSession session, @PathVariable Long id, @Valid @RequestBody UpdateStatusRequest request, java.security.Principal principal) {
    var viewer = owned(session, id);
    return tickets.updateStatus(id, request, viewer.actor(principal));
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
    return tickets.addComment(id, request, viewer.actor(principal));
  }
}
