package com.pranit.helpdesk.portfolio;

import com.pranit.helpdesk.domain.Priority;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

@Service
@Profile("portfolio")
@RequiredArgsConstructor
public class TicketAssistant {
  private final SupportEmbeddings embeddings;

  public record Draft(
      String category, String question, String suggestion, boolean modelAvailable) {}

  public Priority priority(String title, String description) {
    return Priority.valueOf(classifyPriority((title + " " + description).toLowerCase(Locale.ROOT)));
  }

  private record Intent(String category, String example, String request) {}

  private static final List<Intent> INTENTS =
      List.of(
          new Intent(
              "Billing",
              "charged twice duplicate payment double debit",
              "Please check for a duplicate charge and confirm the next steps."),
          new Intent(
              "Billing",
              "refund pending returned purchase money not received",
              "Please check the refund status and expected processing time."),
          new Intent(
              "Delivery",
              "delivered missing package never arrived",
              "Please verify the delivery record and help locate my parcel."),
          new Intent(
              "Product defect",
              "battery not charging power charger cable",
              "Please help me check the charging issue and advise whether a repair is needed."),
          new Intent(
              "Product defect",
              "damaged broken cracked defective replacement",
              "Please check whether this qualifies for repair or replacement."),
          new Intent(
              "General support",
              "login account access password sign in",
              "Please help me restore access to my account."));

  private String bestRequest(String text, String category, String fallback) {
    if (!embeddings.available()) return fallback;
    double bestScore = 0.50;
    String result = fallback;
    for (Intent intent : INTENTS) {
      if (!intent.category().equals(category)) continue;
      double score = embeddings.similarity(text, intent.example());
      if (score > bestScore) {
        result = intent.request();
        bestScore = score;
      }
    }
    return result;
  }

  public Draft improve(String description) {
    String text = description.strip();
    String normalized = text.toLowerCase(Locale.ROOT);
    String category = classifyCategory(normalized);
    String question =
        switch (category) {
          case "Billing" ->
              "When did this happen and what status does the order show? Leave out bank details.";
          case "Delivery" -> "When was delivery expected and what was the last tracking update?";
          case "Product defect" -> "Which device is affected and when did the issue start?";
          default -> "What did you expect to happen and what happened instead?";
        };
    String request =
        switch (category) {
          case "Billing" -> "Please check the transaction status and advise on the next steps.";
          case "Delivery" -> "Please check the shipment and confirm the expected delivery date.";
          case "Product defect" ->
              "Please help me diagnose the issue and explain my repair options.";
          default -> "Please let me know how to resolve this issue.";
        };
    request = bestRequest(normalized, category, request);
    if (containsAny(normalized, "order|checkout")
        && containsAny(
            normalized,
            "pending|missing|not showing|not visible|not placed|not confirmed|not received|no"
                + " confirmation")) {
      request =
          "Please verify the payment and confirm whether the order was created. If it was not,"
              + " please advise when I can expect a refund.";
    }
    if ("CRITICAL".equals(classifyPriority(normalized))) {
      question = "Describe the safety concern without attempting to reproduce it.";
      request = "Please escalate this safety concern for urgent review.";
    }
    // Preserve the customer's facts. Never invent troubleshooting or transaction details.
    String draft = ProfessionalDraft.write(text, request);
    return new Draft(category, question, draft, embeddings.available());
  }

  String classifyCategory(String text) {
    // Explicit symptoms are stronger evidence than the nearest embedding.
    if (containsAny(
        text, "not charging|won't charge|will not charge|stopped charging|not powering on")) {
      return "Product defect";
    }
    if (containsAny(
        text,
        "refund|payment|charged|deducted|debited|upi|billing|paid twice|debit|double"
            + " charge|duplicate charge")) {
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

  String classifyPriority(String text) {
    if (containsAny(text, "fire|smoke|injury|electric shock")) {
      return "CRITICAL";
    }
    if (containsAny(text, "urgent|not working|not charging|refund|broken")) {
      return "HIGH";
    }
    return "MEDIUM";
  }

  private boolean containsAny(String text, String alternatives) {
    return java.util.regex.Pattern.compile("\\b(?:" + alternatives + ")\\b").matcher(text).find();
  }
}
