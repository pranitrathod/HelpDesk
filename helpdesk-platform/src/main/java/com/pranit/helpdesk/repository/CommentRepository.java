package com.pranit.helpdesk.repository;

import com.pranit.helpdesk.domain.TicketComment;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CommentRepository extends JpaRepository<TicketComment, Long> {
  long countByTicketId(Long ticketId);

  @EntityGraph(attributePaths = "author")
  List<TicketComment> findByTicketIdOrderByCreatedAtAsc(Long ticketId);
}
