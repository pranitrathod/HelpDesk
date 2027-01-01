package com.pranit.helpdesk.portfolio;

import static org.junit.jupiter.api.Assertions.*;

import com.pranit.helpdesk.domain.Priority;
import com.pranit.helpdesk.domain.TicketStatus;
import com.pranit.helpdesk.dto.TicketResponse;
import com.pranit.helpdesk.portfolio.IncidentCorrelation.Report;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

class IncidentCorrelationTest {
  private Report report(long id, long customer, int minutes, String title, String body) {
    var time = Instant.EPOCH.plusSeconds(60L * minutes);
    // Two different accounts can have the same display name.
    return new Report(
        customer,
        new TicketResponse(
            id, title, body, Priority.MEDIUM, TicketStatus.OPEN, "Sam", null, time, time, null));
  }

  private final Report first =
      report(
          1,
          10,
          0,
          "UPI payment succeeded but order is missing",
          "I paid via UPI on Android. My order is still pending.");
  private final Report second =
      report(
          2,
          20,
          30,
          "No order confirmation after checkout",
          "The payment was debited but I cannot see the order on the website.");

  @Test
  void noModelDoesNotProposeMatches() throws Exception {
    var matcher = new IncidentCorrelation(new SupportEmbeddings(""));
    assertTrue(matcher.groups(List.of(first, second)).isEmpty());
  }

  @Test
  @EnabledIfEnvironmentVariable(named = "TEST_MODEL_PATH", matches = ".+")
  void matchesAcrossPeopleAndChecksEveryPair() throws Exception {
    var matcher = new IncidentCorrelation(new SupportEmbeddings(System.getenv("TEST_MODEL_PATH")));
    var refund =
        report(
            3,
            30,
            2,
            "Refund is missing",
            "I paid via UPI on Android. My refund is still pending.");
    var declined = report(4, 40, 3, "Card payment declined at checkout", "No order.");
    var late = report(5, 50, 31, first.ticket().getTitle(), first.ticket().getDescription());
    var groups = matcher.groups(List.of(second, late, declined, first, refund));
    assertEquals(1, groups.size());
    assertEquals(List.of(first.ticket(), second.ticket()), groups.get(0).reports());
    assertEquals(2, groups.get(0).customers());
    assertEquals(0.621, groups.get(0).similarity(), 0.002);
    assertTrue(matcher.groups(List.of(first, new Report(10, second.ticket()))).isEmpty());
    assertTrue(matcher.groups(List.of(first, late)).isEmpty());
    var unrelated =
        report(
            6, 60, 4, "Missing checkout icon", "My keyboard is damaged and the screen has cracks.");
    assertTrue(matcher.groups(List.of(first, unrelated)).isEmpty());
    var outage = report(7, 70, 1, "Login error", "Cannot access the portal after sign in.");
    var another = report(8, 80, 3, "Login error", "Cannot access the portal after sign in.");
    assertEquals(1, matcher.groups(List.of(outage, another)).size());
  }
}
