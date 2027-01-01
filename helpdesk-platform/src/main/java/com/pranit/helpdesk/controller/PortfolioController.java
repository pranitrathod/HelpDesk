package com.pranit.helpdesk.controller;

import com.pranit.helpdesk.dto.ArticleResponse;
import com.pranit.helpdesk.dto.CatalogItemResponse;
import com.pranit.helpdesk.dto.TicketResponse;
import com.pranit.helpdesk.portfolio.AccountService;
import com.pranit.helpdesk.portfolio.SupportAccessService;
import com.pranit.helpdesk.portfolio.TicketPayments;
import com.pranit.helpdesk.service.KnowledgeBaseService;
import com.pranit.helpdesk.service.ServiceCatalogService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/demo")
@Profile("portfolio")
@RequiredArgsConstructor
public class PortfolioController {
  private final SupportAccessService access;
  private final AccountService accounts;
  private final TicketPayments payments;
  private final ServiceCatalogService catalog;
  private final KnowledgeBaseService articles;

  record EmailSetup(
      @NotBlank @Size(max = 254) String email, @NotBlank @Size(max = 72) String password) {}

  @PostMapping("/account/email")
  public void addEmail(Principal principal, @Valid @RequestBody EmailSetup request) {
    try {
      if (accounts.addMissingEmail(principal.getName(), request.email(), request.password()))
        return;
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
      List<SupportAccessService.Member> agents,
      List<TicketPayments.Charge> charges) {}

  @GetMapping("/bootstrap")
  public Bootstrap bootstrap(Principal principal, CsrfToken csrf) {
    var viewer = access.open(principal.getName());
    var self = viewer.self();
    return new Bootstrap(
        viewer.needsEmail(),
        self.role(),
        self.name() + " (" + self.role() + ")",
        csrf.getToken(),
        access.visibleTickets(viewer),
        catalog.listActive(),
        articles.listPublished(),
        viewer.agents(),
        payments.chargesForCustomers(viewer.customers()));
  }
}
