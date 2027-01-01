package com.pranit.helpdesk.portfolio;

import com.pranit.helpdesk.dto.TicketResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Compares only reports already scoped to the staff member's workspace. */
@Component
@Profile("portfolio")
@RequiredArgsConstructor
final class IncidentCorrelation {
  private static final Duration WINDOW = Duration.ofMinutes(30);
  private final SupportEmbeddings embeddings;

  record Report(long customerId, TicketResponse ticket) {}

  record Cluster(List<TicketResponse> reports, long customers, double similarity, Topic topic) {}

  private record Candidate(Report report, Topic topic, float[] vector) {}

  enum Topic {
    CHECKOUT("payment-callbacks", 0.60),
    DUPLICATE("duplicate-charge", 0.75),
    DECLINED("incident-review", 0.78),
    REFUND("incident-review", 0.78),
    OTHER("incident-review", 0.82);

    final String runbook;
    final double threshold;

    Topic(String runbook, double threshold) {
      this.runbook = runbook;
      this.threshold = threshold;
    }

    // Similar payment vocabulary can describe incompatible outcomes.
    static Topic classify(String text) {
      String lower = text.toLowerCase(Locale.ROOT);
      if (lower.matches("(?s).*(refund|reversal).*")) return REFUND;
      if (lower.matches("(?s).*(declined|invalid pin|payment failed|payment rejected).*"))
        return DECLINED;
      if (lower.matches("(?s).*(charged twice|paid twice|duplicate charge|double debit).*"))
        return DUPLICATE;
      if (lower.matches("(?s).*(checkout|upi|payment|debit|money left|paid|charged).*")
          && lower.matches(
              "(?s).*(missing|pending|no order|not received|no confirmation|cannot see|not"
                  + " confirmed|not visible|not showing|not placed|not created|spinning|never"
                  + " appeared).*"))
        return CHECKOUT;
      return OTHER;
    }
  }

  private Candidate encode(Report report) {
    var ticket = report.ticket();
    String body = ticket.getDescription();
    // Ignore the greeting and closing request added by the writing assistant.
    if (body.startsWith("Hello Support Team,\n\n") && body.endsWith("Thank you.")) {
      body = body.split("\n\n", 3)[1];
    }
    String text = ticket.getTitle() + " " + body;
    return new Candidate(report, Topic.classify(text), embeddings.vector(text));
  }

  List<Cluster> groups(List<Report> reports) {
    if (!embeddings.available()) return List.of();
    var ordered =
        reports.stream()
            .sorted(
                Comparator.comparing((Report r) -> r.ticket().getCreatedAt())
                    .thenComparing(r -> r.ticket().getId()))
            .map(this::encode)
            .toList();
    var groups = new ArrayList<Group>();
    for (var candidate : ordered) {
      boolean matched = false;
      for (var group : groups) {
        if (group.tryAdd(candidate)) {
          matched = true;
          break;
        }
      }
      if (!matched) {
        groups.add(new Group(candidate));
      }
    }
    return groups.stream()
        .filter(group -> group.members.size() > 1)
        .map(Group::snapshot)
        .filter(cluster -> cluster.customers() > 1)
        .toList();
  }

  private static final class Group {
    private final List<Candidate> members = new ArrayList<>();
    private double minimum = 1;

    Group(Candidate first) {
      members.add(first);
    }

    // Require every pair to match. A bridge ticket must not join unrelated reports.
    boolean tryAdd(Candidate next) {
      var first = members.get(0);
      if (first.topic() != next.topic()) return false;
      var span =
          Duration.between(
              first.report().ticket().getCreatedAt(), next.report().ticket().getCreatedAt());
      if (span.compareTo(WINDOW) > 0) return false;
      double score = minimum;
      for (var member : members) {
        score = Math.min(score, SupportEmbeddings.dot(member.vector(), next.vector()));
        if (score < next.topic().threshold) return false;
      }
      members.add(next);
      minimum = score;
      return true;
    }

    Cluster snapshot() {
      var reports = members.stream().map(Candidate::report).toList();
      return new Cluster(
          reports.stream().map(Report::ticket).toList(),
          reports.stream().map(Report::customerId).distinct().count(),
          minimum,
          members.get(0).topic());
    }
  }
}
