package com.pranit.helpdesk.portfolio;

import java.util.Locale;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Profile("portfolio")
@RestController
@RequestMapping("/api/demo/intelligence")
public class IntelligenceController {

  private final TicketAssistant assistant;
  private final SupportEmbeddings embeddings;

  private final com.pranit.helpdesk.repository.KnowledgeArticleRepository articles;

  public IntelligenceController(TicketAssistant assistant, SupportEmbeddings embeddings,
      com.pranit.helpdesk.repository.KnowledgeArticleRepository articles) {
    this.assistant = assistant;
    this.embeddings = embeddings;
    this.articles = articles;
  }

  private String guidance(String text, String category, String priority) {
    String fallback = suggestedAction(category, priority);
    if (!embeddings.available() || "CRITICAL".equals(priority)) return fallback;
    // The warranty article tells customers to create a ticket. Staff already have one.
    if ("Product defect".equals(category)) return fallback;
    double best = 0.42;
    String result = fallback;
    for (var article : articles.findByPublishedTrueOrderByUpdatedAtDesc()) {
      if (!eligible(category, article.getSlug(), text)) continue;
      double score = embeddings.similarity(text, article.getTitle() + " " + article.getSummary());
      if (score > best) {
        best = score;
        result = article.getContent() + " (KB-" + article.getId() + " · " + article.getTitle() + ")";
      }
    }
    return result;
  }

  static boolean eligible(String category, String slug, String text) {
    return switch (category) {
      case "Billing" -> "duplicate-charge".equals(slug)
          ? text.matches("(?s).*(duplicate|twice|double|two charges).*")
          : "payment-callbacks".equals(slug) && text.matches("(?s).*(pending|missing|confirmation|checkout).*");
      case "Product defect" -> "warranty".equals(slug);
      case "Delivery" -> "returns".equals(slug) && text.matches("(?s).*(replacement|return).*");
      default -> false;
    };
  }

  public record Complaint(String text) {}

  @PostMapping
  public Map<String, String> analyze(@RequestBody Complaint complaint) {
    String text = complaint.text() == null ? "" : complaint.text().toLowerCase(Locale.ROOT);

    if (text.isBlank() || text.length() > 4201) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "Enter 1–4201 characters.");
    String category = assistant.classifyCategory(text);
    String priority = assistant.classifyPriority(text);
    return Map.of(
        "category", category,
        "priority", priority,
        "suggestion", guidance(text, category, priority));
  }

  private String suggestedAction(String category, String priority) {
    if ("CRITICAL".equals(priority)) {
      return "Advise the customer to stop using the product and escalate to the safety team immediately.";
    }

    return switch (category) {
      case "Billing" ->
          "Verify the transaction and refund eligibility; escalate discrepancies to billing.";
      case "Product defect" ->
          "Verify warranty and product details; arrange technical inspection.";
      case "Delivery" ->
          "Check shipment status and contact the logistics team.";
      default ->
          "Collect product and order details, then assign the appropriate support team.";
    };
  }

}
