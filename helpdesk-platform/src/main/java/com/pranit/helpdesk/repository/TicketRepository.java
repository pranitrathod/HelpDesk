package com.pranit.helpdesk.repository;

import com.pranit.helpdesk.domain.Ticket;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TicketRepository extends JpaRepository<Ticket, Long> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select t from Ticket t where t.id = :id")
  Optional<Ticket> findForUpdate(@Param("id") Long id);

  @Query(
      """
      select t.requester.id from Ticket t
      where t.id = :id and t.duplicateOfId is null
      """)
  Optional<Long> findRequesterId(@Param("id") long id);

  long countByRequesterId(Long requesterId);

  long countByRequesterIdAndDuplicateOfIdIsNull(Long requesterId);

  @EntityGraph(attributePaths = {"requester", "assignee"})
  List<Ticket> findByRequesterIdAndDuplicateOfIdIsNullOrderByCreatedAtDesc(Long requesterId);

  @EntityGraph(attributePaths = {"requester", "assignee"})
  List<Ticket> findByDuplicateOfIdIsNullOrderByCreatedAtDesc();

  @EntityGraph(attributePaths = {"requester", "assignee"})
  @Query(
      """
      select t from Ticket t
      where t.requester.id in :customers and t.duplicateOfId is null
      order by t.id desc
      """)
  List<Ticket> findVisibleTickets(@Param("customers") List<Long> customers);
}
