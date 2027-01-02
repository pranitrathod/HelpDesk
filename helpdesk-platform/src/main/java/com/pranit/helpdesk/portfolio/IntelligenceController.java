package com.pranit.helpdesk.portfolio;

import com.pranit.helpdesk.repository.KnowledgeArticleRepository;
import java.util.Locale;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@Profile("portfolio")
@RestController
@RequestMapping("/api/demo/intelligence")
public class IntelligenceController {

  private static final double MIN_ARTICLE_SIMILARITY = 0.42;
  private final SupportEmbeddings embeddings;

  private final KnowledgeArticleRepository articles;

  public IntelligenceController(SupportEmbeddings embeddings, KnowledgeArticleRepository articles) {
    this.embeddings = embeddings;
    this.articles = articles;
  }

  public record Complaint(String text) {}

  @PostMapping
  public Map<String, String> analyze(@RequestBody Complaint complaint) {
    String text = complaint.text() == null ? "" : complaint.text().toLowerCase(Locale.ROOT);

    if (text.isBlank() || text.length() > 4201)
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter 1–4201 characters.");
    String category = classifyCategory(text);
    String priority = classifyPriority(text);
    return Map.of(
        "category", category,
        "priority", priority,
        "suggestion", guidance(text, category, priority));
  }

  private String guidance(String text, String category, String priority) {
    String fallback = suggestedAction(category, priority);
    if (!embeddings.available() || "CRITICAL".equals(priority)) return fallback;
    // The warranty article tells customers to create a ticket. Staff already have one.
    if ("Product defect".equals(category)) return fallback;
    double best = MIN_ARTICLE_SIMILARITY;
    String result = fallback;
    for (var article : articles.findByPublishedTrueOrderByUpdatedAtDesc()) {
      if (!eligible(category, article.getSlug(), text)) continue;
      double score = embeddings.similarity(text, article.getTitle() + " " + article.getSummary());
      if (score > best) {
        best = score;
        result =
            article.getContent() + " (KB-" + article.getId() + " · " + article.getTitle() + ")";
      }
    }
    return result;
  }

  static boolean eligible(String category, String slug, String text) {
    return switch (slug) {
      case "duplicate-charge" ->
          "Billing".equals(category) && containsAny(text, "duplicate|twice|double|two charges");
      case "payment-callbacks" ->
          "Billing".equals(category) && containsAny(text, "pending|missing|confirmation|checkout");
      case "warranty" -> "Product defect".equals(category);
      case "returns" -> "Delivery".equals(category) && containsAny(text, "replacement|return");
      default -> false;
    };
  }

  private String classifyCategory(String text) {
    // Explicit symptoms are stronger evidence than the nearest embedding.
    if (containsAny(text, "not charging|won't charge|will not charge|stopped charging|not powering on")) {
      return "Product defect";
    }
    if (containsAny(text, "refund|payment|charged|billing|paid twice|debit|double charge|duplicate charge")) {
      return "Billing";
    }
    if (containsAny(text, "broken|defect|not working|fault|cooling|damaged|warranty")) {
      return "Product defect";
    }
    if (containsAny(text, "delivery|shipping|late|parcel|shipment")) {
      return "Delivery";
    }
    return embeddings.available() ? embeddings.route(text) : "General support";
  }

  private String classifyPriority(String text) {
    if (containsAny(text, "fire|smoke|injury|electric shock")) {
      return "CRITICAL";
    }
    if (containsAny(text, "urgent|not working|not charging|refund|broken")) {
      return "HIGH";
    }
    return "MEDIUM";
  }

  private String suggestedAction(String category, String priority) {
    if ("CRITICAL".equals(priority)) {
      return "Advise the customer to stop using the product and escalate to the safety team"
                 + " immediately.";
    }

    return switch (category) {
      case "Billing" ->
          "Verify the transaction and refund eligibility; escalate discrepancies to billing.";
      case "Product defect" -> "Verify warranty and product details; arrange technical inspection.";
      case "Delivery" -> "Check shipment status and contact the logistics team.";
      default -> "Collect product and order details, then assign the appropriate support team.";
    };
  }

  private static boolean containsAny(String text, String alternatives) {
    return java.util.regex.Pattern.compile("\\b(?:" + alternatives + ")\\b").matcher(text).find();
  }
}
