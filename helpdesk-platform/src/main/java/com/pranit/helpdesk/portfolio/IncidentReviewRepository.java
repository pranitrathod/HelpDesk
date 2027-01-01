package com.pranit.helpdesk.portfolio;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@Profile("portfolio")
@RequiredArgsConstructor
class IncidentReviewRepository {
  private final JdbcTemplate jdbc;

  record State(String decision, String finding) {
    static final State PROPOSED = new State("PROPOSED", "");
  }

  // Reviews and resolutions share this lock so both see the latest decision for the scope.
  void lockScope(String scope) {
    jdbc.queryForObject(
        "select scope from support_scopes where scope=? for update", String.class, scope);
  }

  State find(String scope, String revision) {
    return jdbc
        .query(
            "select decision, finding from incident_reviews where scope=? and revision=?",
            (row, index) -> new State(row.getString("decision"), row.getString("finding")),
            scope,
            revision)
        .stream()
        .findFirst()
        .orElse(State.PROPOSED);
  }

  void save(String scope, long actor, InvestigationService.Review review) {
    int updated =
        jdbc.update(
            """
            update incident_reviews
            set decision=?, finding=?, reviewed_by=?, reviewed_at=CURRENT_TIMESTAMP
            where scope=? and revision=?
            """,
            review.decision(),
            review.finding(),
            actor,
            scope,
            review.revision());
    if (updated == 0) {
      jdbc.update(
          """
          insert into incident_reviews(scope, revision, decision, finding, reviewed_by, reviewed_at)
          values (?, ?, ?, ?, ?, CURRENT_TIMESTAMP)
          """,
          scope,
          review.revision(),
          review.decision(),
          review.finding(),
          actor);
    }
  }
}
