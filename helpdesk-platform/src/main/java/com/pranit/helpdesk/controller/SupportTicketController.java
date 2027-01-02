package com.pranit.helpdesk.controller;

import com.pranit.helpdesk.dto.AddCommentRequest;
import com.pranit.helpdesk.dto.AssignTicketRequest;
import com.pranit.helpdesk.dto.CommentResponse;
import com.pranit.helpdesk.dto.CreateTicketRequest;
import com.pranit.helpdesk.dto.TicketResponse;
import com.pranit.helpdesk.dto.UpdateStatusRequest;
import com.pranit.helpdesk.portfolio.RetrySafeTicketCreator;
import com.pranit.helpdesk.portfolio.SupportAccessService;
import com.pranit.helpdesk.portfolio.TicketAssistant;
import com.pranit.helpdesk.portfolio.TicketConversation;
import com.pranit.helpdesk.portfolio.TicketJournal;
import com.pranit.helpdesk.service.TicketService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/demo")
@Profile("portfolio")
@RequiredArgsConstructor
public class SupportTicketController {
  private final SupportAccessService access;
  private final TicketService tickets;
  private final TicketAssistant assistant;
  private final TicketJournal journal;
  private final RetrySafeTicketCreator creator;
  private final TicketConversation comments;

  record DraftRequest(@NotBlank @Size(max = 4000) String description) {}

  @PostMapping("/draft")
  public TicketAssistant.Draft draft(@Valid @RequestBody DraftRequest request) {
    return assistant.improve(request.description());
  }

  record Report(
      @NotBlank @Size(max = 200) String title, @NotBlank @Size(max = 4000) String description) {}

  @GetMapping("/tickets/{id}/history")
  public List<TicketJournal.Entry> history(Principal principal, @PathVariable Long id) {
    return journal.list(id, access.requireOwner(access.open(principal.getName()), id));
  }

  @PostMapping("/tickets")
  @ResponseStatus(HttpStatus.CREATED)
  public TicketResponse create(
      Principal principal,
      @Valid @RequestBody Report report,
      @RequestHeader(value = "Idempotency-Key", required = false) String key) {
    var viewer = access.open(principal.getName());
    var request = new CreateTicketRequest();
    request.setTitle(report.title());
    request.setDescription(report.description());
    request.setPriority(assistant.priority(report.title(), report.description()));
    return creator.create(viewer.self().id(), key, request);
  }

  @PatchMapping("/tickets/{id}/assign")
  public TicketResponse assign(
      Principal principal, @PathVariable Long id, @Valid @RequestBody AssignTicketRequest request) {
    var viewer = access.open(principal.getName());
    access.requireOwner(viewer, id);
    if (viewer.agents().stream()
        .noneMatch(agent -> Objects.equals(agent.id(), request.getAgentId())))
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Choose an agent in this workspace.");
    return tickets.assign(id, request, viewer.self().id());
  }

  @PatchMapping("/tickets/{id}/status")
  public TicketResponse status(
      Principal principal, @PathVariable Long id, @Valid @RequestBody UpdateStatusRequest request) {
    var viewer = access.open(principal.getName());
    access.requireOwner(viewer, id);
    return tickets.updateStatus(id, request, viewer.self().id());
  }

  @GetMapping("/tickets/{id}/comments")
  public List<CommentResponse> comments(Principal principal, @PathVariable Long id) {
    access.requireOwner(access.open(principal.getName()), id);
    return tickets.comments(id);
  }

  @PostMapping("/tickets/{id}/comments")
  public CommentResponse comment(
      Principal principal, @PathVariable Long id, @Valid @RequestBody AddCommentRequest request) {
    var viewer = access.open(principal.getName());
    access.requireOwner(viewer, id);
    return comments.post(id, request, viewer.self().id());
  }
}
