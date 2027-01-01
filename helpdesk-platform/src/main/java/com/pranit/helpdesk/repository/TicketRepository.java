package com.pranit.helpdesk.repository;

import com.pranit.helpdesk.domain.Ticket;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketRepository extends JpaRepository<Ticket, Long> {
  @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  @org.springframework.data.jpa.repository.Query("select t from Ticket t where t.id = :id")
  java.util.Optional<Ticket> findForUpdate(
      @org.springframework.data.repository.query.Param("id") Long id);

  boolean existsByIdAndRequesterId(Long id, Long requesterId);

  long countByRequesterId(Long requesterId);

  boolean existsByIdAndRequesterIdAndDuplicateOfIdIsNull(Long id, Long requesterId);

  long countByRequesterIdAndDuplicateOfIdIsNull(Long requesterId);

  List<Ticket> findByRequesterIdAndDuplicateOfIdIsNullOrderByCreatedAtDesc(Long requesterId);

  List<Ticket> findByDuplicateOfIdIsNullOrderByCreatedAtDesc();

  List<Ticket> findByRequesterIdOrderByCreatedAtDesc(Long requesterId);

  List<Ticket> findAllByOrderByCreatedAtDesc();
}
