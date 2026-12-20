package com.pranit.helpdesk.portfolio;

import com.pranit.helpdesk.dto.TicketResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.BiPredicate;

final class IncidentCorrelation {
  static final Duration WINDOW = Duration.ofMinutes(30L);

  private IncidentCorrelation() {}

  static String workflow(String report) {
    String text = report.toLowerCase(Locale.ROOT);
    if (text.contains("refund") || text.contains("reversal")) {
      return "refund";
    }
    if (text.contains("declined") || text.contains("invalid pin")) {
      return "payment-declined";
    }
    if (text.matches("(?s).*(checkout|upi|payment|debited|money left|paid twice).*")) {
      return "checkout";
    }
    return "unknown";
  }

  static List<List<TicketResponse>> groups(
      List<TicketResponse> reports, BiPredicate<TicketResponse, TicketResponse> similar) {
    var chronological =
        Comparator.comparing(TicketResponse::getCreatedAt).thenComparing(TicketResponse::getId);
    var groups = new ArrayList<List<TicketResponse>>();
    for (var report : reports.stream().sorted(chronological).toList()) {
      String text = report.getTitle() + " " + report.getDescription();
      if (!"checkout".equals(workflow(text))) continue;
      addToFirstMatchingGroup(groups, report, similar);
    }
    return groups.stream().filter(group -> group.size() >= 2).toList();
  }

  private static void addToFirstMatchingGroup(
      List<List<TicketResponse>> groups,
      TicketResponse report,
      BiPredicate<TicketResponse, TicketResponse> similar) {
    // Measure from the first report so a chain of near matches cannot extend the window.
    for (var group : groups) {
      var first = group.get(0);
      var deadline = first.getCreatedAt().plus(WINDOW);
      if (!report.getCreatedAt().isAfter(deadline) && similar.test(first, report)) {
        group.add(report);
        return;
      }
    }
    var newGroup = new ArrayList<TicketResponse>();
    newGroup.add(report);
    groups.add(newGroup);
  }
}
