package com.pranit.helpdesk.portfolio;

import com.pranit.helpdesk.domain.Priority;
import com.pranit.helpdesk.repository.KnowledgeArticleRepository;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

@Profile("portfolio")
@Service
@RequiredArgsConstructor
public class TriageService {
  private static final double MIN_ARTICLE_SCORE = 0.42;
  private final TicketAssistant assistant;
  private final SupportEmbeddings embeddings;
  private final KnowledgeArticleRepository articles;

  public record Recommendation(String category, Priority priority, String suggestion) {}

  public Recommendation analyze(String complaint) {
    String text = complaint.toLowerCase(Locale.ROOT);
    String category = assistant.classifyCategory(text);
    Priority priority = assistant.classifyPriority(text);
    return new Recommendation(category, priority, guidance(text, category, priority));
  }

  private String guidance(String text, String category, Priority priority) {
    String fallback = suggestedAction(category, priority);
    if (!embeddings.available() || priority == Priority.CRITICAL) return fallback;
    // The warranty article tells customers to create a ticket. Staff already have one.
    if ("Product defect".equals(category)) return fallback;
    double best = MIN_ARTICLE_SCORE;
    String result = fallback;
    for (var article : articles.findByPublishedTrueOrderByUpdatedAtDesc()) {
      if (!eligible(category, article.getSlug(), text)) continue;
      double score = embeddings.similarity(text, article.getTitle() + " " + article.getSummary());
      if (score > best) {
        best = score;
        result = article.getContent() + " See “" + article.getTitle() + "” in the FAQ.";
      }
    }
    return result;
  }

  static boolean eligible(String category, String slug, String text) {
    return switch (category) {
      case "Billing" ->
          "duplicate-charge".equals(slug)
              ? text.matches("(?s).*(duplicate|twice|double|two charges).*")
              : "payment-callbacks".equals(slug)
                  && text.matches("(?s).*(pending|missing|confirmation|checkout).*");
      case "Delivery" -> "returns".equals(slug) && text.matches("(?s).*(replacement|return).*");
      default -> false;
    };
  }

  private String suggestedAction(String category, Priority priority) {
    if (priority == Priority.CRITICAL) {
      return "Advise the customer to stop using the product and escalate to the safety team"
                 + " immediately.";
    }

    return switch (category) {
      case "Billing" ->
          "Verify the transaction and refund eligibility. Escalate discrepancies to billing.";
      case "Product defect" -> "Verify warranty and product details. Arrange technical inspection.";
      case "Delivery" -> "Check shipment status and contact the logistics team.";
      default -> "Collect product and order details, then assign the appropriate support team.";
    };
  }
}
