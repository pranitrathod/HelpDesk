package com.pranit.helpdesk.controller;

import com.pranit.helpdesk.domain.*;
import com.pranit.helpdesk.dto.*;
import com.pranit.helpdesk.portfolio.DemoAccounts;
import com.pranit.helpdesk.portfolio.InvestigationService;
import com.pranit.helpdesk.portfolio.ReceiptPdf;
import com.pranit.helpdesk.portfolio.TicketAssistant;
import com.pranit.helpdesk.portfolio.TicketJournal;
import com.pranit.helpdesk.portfolio.TicketPayments;
import com.pranit.helpdesk.portfolio.WorkspaceService;
import com.pranit.helpdesk.portfolio.WorkspaceService.Viewer;
import com.pranit.helpdesk.repository.TicketRepository;
import com.pranit.helpdesk.service.*;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/demo")
@Profile("portfolio")
@RequiredArgsConstructor
public class PortfolioController {
  private final DemoAccounts accounts;
  private final TicketService tickets;
  private final WorkspaceService spaces;
  private final ServiceCatalogService catalog;
  private final KnowledgeBaseService articles;

  private final InvestigationService investigations;
  private final TicketJournal journal;
  private final com.pranit.helpdesk.portfolio.RetrySafeTicketCreator creator;
  private final TicketRepository ticketRows;

  private final TicketPayments payments;
  private final TicketAssistant assistant;

  @GetMapping("/payments")
  public List<TicketPayments.Charge> receipts(HttpSession session) {
    return payments.charges(viewer(session).self().id()).stream()
        .filter(c -> c.paidAt() != null)
        .toList();
  }

  @PostMapping("/payments")
  public TicketPayments.Charge pay(
      HttpSession session, @Valid @RequestBody TicketPayments.Checkout checkout) {
    return payments.pay(viewer(session).self().id(), checkout);
  }

  record DraftRequest(@NotBlank @Size(max = 4000) String description) {}

  @PostMapping("/draft")
  public TicketAssistant.Draft draft(@Valid @RequestBody DraftRequest request) {
    return assistant.improve(request.description());
  }

  record Report(
      @NotBlank @Size(max = 200) String title, @NotBlank @Size(max = 4000) String description) {}

  record EmailSetup(
      @NotBlank @Size(max = 254) String email, @NotBlank @Size(max = 72) String password) {}

  @PostMapping("/account/email")
  public void addEmail(HttpSession session, @Valid @RequestBody EmailSetup request) {
    var viewer = viewer(session);
    try {
      if (accounts.addMissingEmail(viewer.login(), request.email(), request.password())) return;
    } catch (DataIntegrityViolationException duplicate) {
      // Keep the same response for an unavailable address and an invalid password.
    }
    throw new ResponseStatusException(
        HttpStatus.BAD_REQUEST, "Check the email address and current password.");
  }

  record Bootstrap(
      boolean needsEmail,
      String role,
      String name,
      String csrfToken,
      List<TicketResponse> tickets,
      List<CatalogItemResponse> catalog,
      List<ArticleResponse> articles,
      List<WorkspaceService.Member> agents,
      List<TicketPayments.Charge> charges) {}

  private Viewer viewer(HttpSession session) {
    var viewer = (Viewer) session.getAttribute("portfolioViewer");
    var actor =
        org.springframework.security.core.context.SecurityContextHolder.getContext()
            .getAuthentication();
    if (viewer == null || actor == null || !viewer.login().equalsIgnoreCase(actor.getName()))
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Reload the workspace.");
    return viewer;
  }

  private long owner(HttpSession session, long id) {
    return viewer(session).customers().stream()
        .filter(customer -> ticketRows.existsByIdAndRequesterId(id, customer))
        .findFirst()
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
  }

  @PostMapping("/tickets/{id}/charge")
  public void charge(
      HttpSession session,
      @PathVariable long id,
      @Valid @RequestBody TicketPayments.Request request) {
    payments.request(owner(session, id), id, viewer(session).self().id(), request);
  }

  @PostMapping("/tickets/{id}/proof")
  public void upload(HttpSession session, @PathVariable long id, @RequestParam MultipartFile file)
      throws java.io.IOException {
    payments.attach(owner(session, id), id, ReceiptPdf.validate(file));
  }

  @GetMapping(value = "/tickets/{id}/{kind:receipt|proof}", produces = "application/pdf")
  public ResponseEntity<byte[]> pdf(
      HttpSession session, @PathVariable long id, @PathVariable String kind)
      throws java.io.IOException {
    long customer = owner(session, id);
    byte[] bytes =
        kind.equals("proof")
            ? payments.proof(customer, id)
            : ReceiptPdf.generate(payments.find(customer, id), tickets.get(id).getRequester());
    return ResponseEntity.ok()
        .header("Content-Disposition", "attachment; filename=HelpDesk-" + kind + "-" + id + ".pdf")
        .header("Cache-Control", "no-store")
        .header("Content-Security-Policy", "sandbox")
        .body(bytes);
  }

  @GetMapping("/investigations")
  public InvestigationService.Board investigations(HttpSession session) {
    return investigations.board(viewer(session).customers());
  }

  @PostMapping("/investigations/review")
  public void review(HttpSession session, @RequestBody InvestigationService.Review review) {
    var viewer = viewer(session);
    investigations.review(viewer.customers(), viewer.self().id(), review);
  }

  @PostMapping("/investigations/resolve")
  public void resolve(
      HttpSession session, @Valid @RequestBody InvestigationService.Resolution resolution) {
    var viewer = viewer(session);
    investigations.resolve(viewer.customers(), viewer.self().id(), resolution);
  }

  @GetMapping("/tickets/{id}/history")
  public List<TicketJournal.Entry> history(HttpSession session, @PathVariable Long id) {
    return journal.list(id, owner(session, id));
  }

  @GetMapping("/bootstrap")
  public Bootstrap bootstrap(
      HttpSession session,
      CsrfToken csrf,
      java.security.Principal principal,
      @CookieValue(value = "HD_WORKSPACE", required = false) String key,
      jakarta.servlet.http.HttpServletRequest request,
      jakarta.servlet.http.HttpServletResponse response) {
    var viewer = spaces.open(session, key, principal.getName(), request, response);
    var reports =
        viewer.customers().stream()
            .flatMap(customer -> tickets.list(customer).stream())
            .sorted(Comparator.comparing(TicketResponse::getId).reversed())
            .toList();
    var charges =
        viewer.customers().stream()
            .flatMap(customer -> payments.charges(customer).stream())
            .toList();
    return new Bootstrap(
        accounts.needsEmail(viewer.login()),
        viewer.self().role(),
        viewer.self().name(),
        csrf.getToken(),
        reports,
        catalog.listActive(),
        articles.listPublished(),
        viewer.agents(),
        charges);
  }

  @PostMapping("/tickets")
  @ResponseStatus(HttpStatus.CREATED)
  public TicketResponse create(
      HttpSession session,
      @Valid @RequestBody Report report,
      @RequestHeader(value = "Idempotency-Key", required = false) String key) {
    var viewer = viewer(session);
    var request = new CreateTicketRequest();
    request.setTitle(report.title());
    request.setDescription(report.description());
    request.setPriority(assistant.priority(report.title(), report.description()));
    return creator.create(viewer.self().id(), key, request);
  }

  @PatchMapping("/tickets/{id}/assign")
  public TicketResponse assign(
      HttpSession session, @PathVariable Long id, @RequestBody AssignTicketRequest request) {
    owner(session, id);
    var viewer = viewer(session);
    if (viewer.agents().stream()
        .noneMatch(agent -> Objects.equals(agent.id(), request.getAgentId())))
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Choose an agent in this workspace.");
    return tickets.assign(id, request, viewer.self().id());
  }

  @PatchMapping("/tickets/{id}/status")
  public TicketResponse status(
      HttpSession session, @PathVariable Long id, @Valid @RequestBody UpdateStatusRequest request) {
    owner(session, id);
    var viewer = viewer(session);
    return tickets.updateStatus(id, request, viewer.self().id());
  }

  @GetMapping("/tickets/{id}/comments")
  public List<CommentResponse> comments(HttpSession session, @PathVariable Long id) {
    owner(session, id);
    return tickets.comments(id);
  }

  @PostMapping("/tickets/{id}/comments")
  public synchronized CommentResponse comment(
      HttpSession session, @PathVariable Long id, @Valid @RequestBody AddCommentRequest request) {
    owner(session, id);
    var viewer = viewer(session);
    if (tickets.comments(id).size() >= 20) {
      throw new ResponseStatusException(
          HttpStatus.TOO_MANY_REQUESTS, "Demo comment limit reached.");
    }
    return tickets.addComment(id, request, viewer.self().id());
  }
}
