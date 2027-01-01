package com.pranit.helpdesk.portfolio;

import com.pranit.helpdesk.portfolio.WorkspaceService.Member;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@Profile("portfolio")
@RequiredArgsConstructor
class WorkspaceRepository {
  private final JdbcTemplate jdbc;

  Map<String, Member> members(String workspace) {
    var members = new LinkedHashMap<String, Member>();
    if (workspace == null) return members;
    jdbc.query(
        """
        select m.login, u.id, u.name, u.role
        from workspace_members m join app_users u on u.id = m.user_id
        where m.workspace_id = ? order by u.id
        """,
        row -> {
          String role =
              switch (row.getString("role")) {
                case "AGENT" -> "agent";
                case "ADMIN" -> "admin";
                default -> "customer";
              };
          members.put(
              row.getString("login"), new Member(row.getLong("id"), row.getString("name"), role));
        },
        workspace);
    return members;
  }

  void link(String workspace, String login, long userId) {
    jdbc.update(
        "insert into workspace_members(workspace_id, login, user_id) values(?,?,?)",
        workspace,
        login,
        userId);
  }

  String lockHome(String login) {
    return jdbc.queryForObject(
        "select workspace_id from customer_accounts where login=? for update", String.class, login);
  }

  void setHome(String login, String workspace) {
    jdbc.update("update customer_accounts set workspace_id=? where login=?", workspace, login);
  }
}
