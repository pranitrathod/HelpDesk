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

  IncidentCorrelation() {}

  static String workflow(String report) {
    String text = report.toLowerCase(Locale.ROOT).split("\n\nplease ", 2)[0];
    if (text.contains("refund") || text.contains("reversal")) {
      return "refund";
    }
    if (text.contains("declined") || text.contains("invalid pin")) {
      return "payment-declined";
    }
    if (text.matches("(?s).*(checkout|upi|payment|debited|money left|paid twice|paid).*")
        && text.matches(
            "(?s).*(missing|pending|no order|not received|no confirmation|cannot see|not"
                + " confirmed|not visible|not showing|not placed|not created|spinning).*")) {
      return "checkout";
    }
    return "unknown";
  }

  static List<List<TicketResponse>> groups(
      List<TicketResponse> reports, BiPredicate<TicketResponse, TicketResponse> similar) {
    List<List<TicketResponse>> groups = new ArrayList<>();
    for (TicketResponse report :
        reports.stream()
            .sorted(
                Comparator.comparing(TicketResponse::getCreatedAt)
                    .thenComparing(TicketResponse::getId))
            .toList()) {
      String flow = IncidentCorrelation.workflow(report.getTitle() + " " + report.getDescription());
      if (!flow.equals("checkout")) continue;
      List<TicketResponse> group =
          groups.stream()
              .filter(
                  g -> {
                    TicketResponse anchor = g.get(0);
                    return Duration.between(anchor.getCreatedAt(), report.getCreatedAt())
                                .compareTo(WINDOW)
                            <= 0
                        && similar.test(anchor, report);
                  })
              .findFirst()
              .orElseGet(
                  () -> {
                    List<TicketResponse> fresh = new ArrayList<>();
                    groups.add(fresh);
                    return fresh;
                  });
      group.add(report);
    }
    return groups.stream().filter(g -> g.size() >= 2).toList();
  }
}
