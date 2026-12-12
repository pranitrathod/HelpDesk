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

  private final SupportEmbeddings embeddings;

  private final com.pranit.helpdesk.repository.KnowledgeArticleRepository articles;

  public IntelligenceController(SupportEmbeddings embeddings,
      com.pranit.helpdesk.repository.KnowledgeArticleRepository articles) {
    this.embeddings = embeddings;
    this.articles = articles;
  }

  private String guidance(String text, String category, String priority) {
    String fallback = suggestedAction(category, priority);
    if (!embeddings.available() || "CRITICAL".equals(priority)) return fallback;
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

    if (text.isBlank() || text.length() > 4000) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "Enter 1–4000 characters.");
    String category = embeddings.available() ? embeddings.route(text) : classifyCategory(text);
    String priority = classifyPriority(text);
    String sentiment = containsAny(text, "angry|frustrated|terrible|unacceptable")
        ? "Frustrated" : "Neutral";

    return Map.of(
        "category", category,
        "priority", priority,
        "sentiment", sentiment,
        "suggestion", guidance(text, category, priority),
        "mode", embeddings.available() ? "Spring AI · Potion embeddings · cosine similarity" : "Keyword routing");
  }

  private String classifyCategory(String text) {
    if (containsAny(text, "refund|payment|charged|billing")) {
      return "Billing";
    }
    if (containsAny(text, "broken|defect|not working|fault|cooling")) {
      return "Product defect";
    }
    if (containsAny(text, "delivery|shipping|late|parcel")) {
      return "Delivery";
    }
    return "General support";
  }

  private String classifyPriority(String text) {
    if (containsAny(text, "fire|smoke|injury|electric shock")) {
      return "CRITICAL";
    }
    if (containsAny(text, "urgent|not working|refund|days|broken")) {
      return "HIGH";
    }
    return "MEDIUM";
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

  private boolean containsAny(String text, String alternatives) {
    return text.matches("(?s).*(" + alternatives + ").*");
  }
}
