package com.pranit.helpdesk.controller;

import com.pranit.helpdesk.portfolio.InvestigationService;
import com.pranit.helpdesk.portfolio.SupportAccessService;
import jakarta.validation.Valid;
import java.security.Principal;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/demo")
@Profile("portfolio")
@RequiredArgsConstructor
public class InvestigationController {
  private final SupportAccessService access;
  private final InvestigationService investigations;

  @GetMapping("/investigations")
  public InvestigationService.Board investigations(Principal principal) {
    var viewer = access.open(principal.getName());
    return investigations.board(viewer.scope(), viewer.customers());
  }

  @PostMapping("/investigations/review")
  public void review(Principal principal, @Valid @RequestBody InvestigationService.Review review) {
    var viewer = access.open(principal.getName());
    investigations.review(viewer.scope(), viewer.customers(), viewer.self().id(), review);
  }

  @PostMapping("/investigations/resolve")
  public void resolve(
      Principal principal, @Valid @RequestBody InvestigationService.Resolution resolution) {
    var viewer = access.open(principal.getName());
    investigations.resolve(viewer.scope(), viewer.customers(), viewer.self().id(), resolution);
  }
}
