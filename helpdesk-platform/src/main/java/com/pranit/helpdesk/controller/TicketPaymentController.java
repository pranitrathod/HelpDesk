package com.pranit.helpdesk.controller;

import com.pranit.helpdesk.portfolio.ReceiptPdf;
import com.pranit.helpdesk.portfolio.SupportAccessService;
import com.pranit.helpdesk.portfolio.TicketPayments;
import com.pranit.helpdesk.service.TicketService;
import jakarta.validation.Valid;
import java.io.IOException;
import java.security.Principal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/demo")
@Profile("portfolio")
@RequiredArgsConstructor
public class TicketPaymentController {
  private final SupportAccessService access;
  private final TicketPayments payments;
  private final TicketService tickets;

  @GetMapping("/payments")
  public List<TicketPayments.Charge> receipts(Principal principal) {
    return payments.charges(access.open(principal.getName()).self().id()).stream()
        .filter(c -> c.paidAt() != null)
        .toList();
  }

  @PostMapping("/payments")
  public TicketPayments.Charge pay(
      Principal principal, @Valid @RequestBody TicketPayments.Checkout checkout) {
    return payments.pay(access.open(principal.getName()).self().id(), checkout);
  }

  @PostMapping("/tickets/{id}/charge")
  public void charge(
      Principal principal,
      @PathVariable long id,
      @Valid @RequestBody TicketPayments.Request request) {
    var viewer = access.open(principal.getName());
    payments.request(access.requireOwner(viewer, id), id, viewer.self().id(), request);
  }

  @PostMapping("/tickets/{id}/proof")
  public void upload(Principal principal, @PathVariable long id, @RequestParam MultipartFile file)
      throws IOException {
    payments.attach(
        access.requireOwner(access.open(principal.getName()), id), id, ReceiptPdf.validate(file));
  }

  @GetMapping(value = "/tickets/{id}/{kind:receipt|proof}", produces = "application/pdf")
  public ResponseEntity<byte[]> pdf(
      Principal principal, @PathVariable long id, @PathVariable String kind) throws IOException {
    long customer = access.requireOwner(access.open(principal.getName()), id);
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
}
