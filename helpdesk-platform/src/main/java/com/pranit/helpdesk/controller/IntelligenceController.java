package com.pranit.helpdesk.controller;

import com.pranit.helpdesk.portfolio.TriageService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@Profile("portfolio")
@RestController
@RequiredArgsConstructor
public class IntelligenceController {
  private final TriageService triage;

  // Up to 200 subject characters, one separator and 4,000 description characters.
  public record Complaint(@NotBlank @Size(max = 4201) String text) {}

  @PostMapping("/api/demo/intelligence")
  public TriageService.Recommendation analyze(@Valid @RequestBody Complaint complaint) {
    return triage.analyze(complaint.text());
  }
}
