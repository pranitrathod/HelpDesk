package com.pranit.helpdesk.portfolio;

import com.pranit.helpdesk.dto.AddCommentRequest;
import com.pranit.helpdesk.dto.CommentResponse;
import com.pranit.helpdesk.repository.CommentRepository;
import com.pranit.helpdesk.repository.TicketRepository;
import com.pranit.helpdesk.service.TicketService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Profile("portfolio")
@RequiredArgsConstructor
public class TicketConversation {
  private static final int MAX_COMMENTS = 20;
  private final TicketRepository tickets;
  private final CommentRepository comments;
  private final TicketService ticketService;

  @Transactional
  public CommentResponse post(long ticketId, AddCommentRequest request, long authorId) {
    // Serialize the limit check and insert for this ticket across all application instances.
    tickets
        .findForUpdate(ticketId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    if (comments.countByTicketId(ticketId) >= MAX_COMMENTS) {
      throw new ResponseStatusException(
          HttpStatus.TOO_MANY_REQUESTS, "This ticket has reached its comment limit.");
    }
    return ticketService.addComment(ticketId, request, authorId);
  }
}
