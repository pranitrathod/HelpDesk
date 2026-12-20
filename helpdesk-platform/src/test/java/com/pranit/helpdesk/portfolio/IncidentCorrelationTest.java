package com.pranit.helpdesk.portfolio;

import static org.assertj.core.api.Assertions.assertThat;

import com.pranit.helpdesk.dto.TicketResponse;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class IncidentCorrelationTest {
  @Test
  void windowIncludesThirtyMinutesButDoesNotSlide() {
    var first = report(1, 0, "UPI");
    var boundary = report(2, 1800, "checkout");
    var late = report(3, 1801, "payment");
    var groups = IncidentCorrelation.groups(List.of(late, boundary, first), (a, b) -> true);
    assertThat(groups).containsExactly(List.of(first, boundary));
  }

  @Test
  void refundDeclineAndDissimilarReportsStaySeparate() {
    var reports =
        List.of(
            report(1, 0, "UPI"),
            report(2, 1, "payment declined"),
            report(3, 2, "UPI refund"),
            report(4, 3, "checkout"));
    assertThat(IncidentCorrelation.groups(reports, (a, b) -> b.getId() != 4L)).isEmpty();
  }

  private TicketResponse report(long id, long seconds, String title) {
    return new TicketResponse(
        id,
        title,
        "pending",
        null,
        null,
        null,
        null,
        Instant.EPOCH.plusSeconds(seconds),
        null,
        null);
  }
}
