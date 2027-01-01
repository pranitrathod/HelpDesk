package com.pranit.helpdesk.repository;

import com.pranit.helpdesk.domain.*;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<AppUser, Long> {
  @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  @org.springframework.data.jpa.repository.Query("select u from AppUser u where u.id = :id")
  Optional<AppUser> findForUpdate(@org.springframework.data.repository.query.Param("id") Long id);

  List<AppUser> findByRoleAndActiveTrue(Role role);

  Optional<AppUser> findByUsernameIgnoreCase(String username);

  Optional<AppUser> findByEmailIgnoreCase(String email);

  List<AppUser> findByDemoAndActiveTrueOrderById(boolean demo);
}
