package com.pranit.helpdesk.portfolio;

import java.util.Locale;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

@Profile("portfolio")
@RestController
@RequestMapping("/api/demo/intelligence")
public class IntelligenceController {
  public record Complaint(String text) {}
  @PostMapping
  public Map<String,String> analyze(@RequestBody Complaint complaint) {
    String raw = complaint.text() == null ? "" : complaint.text();
    String s = raw.toLowerCase(Locale.ROOT);
    String category = s.matches("(?s).*(refund|payment|charged|billing).*") ? "Billing" :
      s.matches("(?s).*(broken|defect|not working|fault|cooling).*") ? "Product defect" :
      s.matches("(?s).*(delivery|shipping|late|parcel).*") ? "Delivery" : "General support";
    String priority = s.matches("(?s).*(fire|smoke|injury|electric shock).*") ? "CRITICAL" :
      s.matches("(?s).*(urgent|not working|refund|days|broken).*") ? "HIGH" : "MEDIUM";
    String action = switch(category) {
      case "Billing" -> "Verify the transaction and refund eligibility; escalate discrepancies to billing.";
      case "Product defect" -> "Verify warranty and product details; arrange technical inspection.";
      case "Delivery" -> "Check shipment status and contact the logistics team.";
      default -> "Collect product and order details, then assign the appropriate support team.";
    };
    if (priority.equals("CRITICAL")) action = "Advise the customer to stop using the product and escalate to the safety team immediately.";
    return Map.of("category",category,"priority",priority,"sentiment",s.matches("(?s).*(angry|frustrated|terrible|unacceptable).*")?"Frustrated":"Neutral","suggestion",action,"mode","Rule-based Java engine; no LLM");
  }
}
