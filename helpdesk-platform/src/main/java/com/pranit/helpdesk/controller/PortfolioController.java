package com.pranit.helpdesk.controller;

import com.pranit.helpdesk.domain.*;
import com.pranit.helpdesk.portfolio.WorkspaceAccounts;
import com.pranit.helpdesk.portfolio.WorkspaceAccounts.Member;
import java.security.Principal;
import com.pranit.helpdesk.dto.*;
import com.pranit.helpdesk.repository.UserRepository;
import com.pranit.helpdesk.service.*;
import com.pranit.helpdesk.portfolio.TicketJournal;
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
public class PortfolioController {
  private final WorkspaceAccounts accounts;
  private final TicketService tickets;
  private final UserRepository users;
  private final ServiceCatalogService catalog;
  private final KnowledgeBaseService articles;

  private final InvestigationService investigations;
  private final TicketJournal journal;
  private final com.pranit.helpdesk.portfolio.RetrySafeTicketCreator creator;
  private final TicketRepository ticketRows;

  public PortfolioController(WorkspaceAccounts accounts, TicketService tickets, UserRepository users, ServiceCatalogService catalog, KnowledgeBaseService articles,
      TicketJournal journal, TicketRepository ticketRows, com.pranit.helpdesk.portfolio.RetrySafeTicketCreator creator, InvestigationService investigations) {
    this.accounts = accounts;
    this.investigations = investigations;
    this.journal = journal;
    this.creator = creator;
    this.ticketRows = ticketRows;
    this.tickets = tickets;
    this.users = users;
    this.catalog = catalog;
    this.articles = articles;
  }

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

  record Agent(long id, String name) {}
  record Bootstrap(String role, String username, boolean demo, List<Agent> agents, String csrfToken, List<TicketResponse> tickets, List<CatalogItemResponse> catalog, List<ArticleResponse> articles) {}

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

  record Access(long actor, String role, boolean demo, List<Long> customers, List<Agent> agents) {}

  private Access access(HttpSession session, Principal principal) {
    String name = principal.getName();
    if (Set.of("customer","agent","admin").contains(name)) {
      var v = viewer(session);
      return new Access(v.actor(principal),name,true,List.of(v.customer()),
          List.of(new Agent(v.agent(),"Demo support agent")));
    }
    Member self = accounts.member(name);
    if (self.role().equals("customer"))
      return new Access(self.id(),self.role(),false,List.of(self.id()),List.of());
    List<Member> members = accounts.team(self.team());
    var customers = members.stream().filter(m -> m.role().equals("customer")).map(Member::id).toList();
    var agents = members.stream().filter(m -> m.role().equals("agent"))
        .map(m -> new Agent(m.id(),m.login())).toList();
    return new Access(self.id(),self.role(),false,customers,agents);
  }

  private Long owner(Access access, long id) {
    return access.customers().stream().filter(customer -> ticketRows.existsByIdAndRequesterId(id,customer))
        .findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"Ticket unavailable"));
  }

  @GetMapping("/bootstrap")
  public Bootstrap bootstrap(HttpSession session, CsrfToken csrf, Principal principal,
      @CookieValue(value="HD_WORKSPACE",required=false) String key,
      jakarta.servlet.http.HttpServletRequest request, jakarta.servlet.http.HttpServletResponse response) {
    if (Set.of("customer","agent","admin").contains(principal.getName()))
      openWorkspace(session,key,request,response);
    var access = access(session,principal);
    var queue = access.customers().stream().flatMap(customer -> tickets.list(customer).stream())
        .sorted(Comparator.comparing(TicketResponse::getCreatedAt).reversed()).toList();
    return new Bootstrap(access.role(),principal.getName(),access.demo(),access.agents(),
        csrf.getToken(),queue,catalog.listActive(),articles.listPublished());
  }

  @PostMapping("/invites")
  public Map<String,String> invite(Principal principal,@RequestParam String role) {
    if (principal.getName().equals("admin")) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    return Map.of("code",accounts.invite(accounts.member(principal.getName()),role));
  }

  @GetMapping("/investigations")
  public InvestigationService.Board investigations(HttpSession session,Principal user) {
    var access = access(session,user);
    var boards = access.customers().stream().map(id -> investigations.board(id)).toList();
    return new InvestigationService.Board(
        boards.stream().flatMap(b -> b.incidents().stream()).toList(),
        boards.stream().flatMap(b -> b.separate().stream()).toList(),
        boards.isEmpty() ? "No reports" : boards.get(0).retrieval());
  }

  @PostMapping("/investigations/review")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void review(HttpSession session, Principal user, @RequestBody InvestigationService.Review review) {
    for (Long id : access(session,user).customers()) {
      if (investigations.board(id).incidents().stream().anyMatch(i -> i.revision().equals(review.revision()))) {
        investigations.review(id,review);
        return;
      }
    }
    throw new ResponseStatusException(HttpStatus.CONFLICT,"Refresh the investigation");
  }

  @GetMapping("/tickets/{id}/history")
  public List<TicketJournal.Entry> history(HttpSession session,Principal principal,@PathVariable Long id) {
    return journal.list(id,owner(access(session,principal),id));
  }

  @PostMapping("/tickets")
  @ResponseStatus(HttpStatus.CREATED)
  public TicketResponse create(HttpSession session, Principal principal, @Valid @RequestBody CreateTicketRequest request,
      @RequestHeader(value="Idempotency-Key",required=false) String key) {
    return creator.create(access(session,principal).actor(),key,request);
  }

  @PatchMapping("/tickets/{id}/assign")
  public TicketResponse assign(HttpSession session, Principal principal,@PathVariable Long id,
      @RequestParam(required=false) Long agentId) {
    var access = access(session,principal);
    owner(access,id);
    var target = access.agents().stream().filter(a -> access.demo() || Objects.equals(a.id(),agentId))
        .findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,"Select a workspace agent"));
    var request = new AssignTicketRequest();
    request.setAgentId(target.id());
    return tickets.assign(id,request,access.actor());
  }

  @PatchMapping("/tickets/{id}/status")
  public TicketResponse status(HttpSession session,Principal principal,@PathVariable Long id,
      @Valid @RequestBody UpdateStatusRequest request) {
    var access = access(session,principal);
    owner(access,id);
    if (access.role().equals("agent") && !access.demo() && !ticketRows.existsByIdAndAssigneeId(id,access.actor()))
      throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Only the assigned agent or an admin can update this ticket.");
    return tickets.updateStatus(id,request,access.actor());
  }

  @GetMapping("/tickets/{id}/comments")
  public List<CommentResponse> comments(HttpSession session,Principal principal,@PathVariable Long id) {
    owner(access(session,principal),id);
    return tickets.comments(id);
  }

  @PostMapping("/tickets/{id}/comments")
  public CommentResponse comment(HttpSession session,Principal principal,@PathVariable Long id,
      @Valid @RequestBody AddCommentRequest request) {
    var access = access(session,principal);
    owner(access,id);
    if (access.demo() && tickets.comments(id).size() >= 20)
      throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"Demo comment limit reached.");
    return tickets.addComment(id,request,access.actor());
  }
}
