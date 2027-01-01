package com.pranit.helpdesk.repository;

import com.pranit.helpdesk.domain.AppUser;
import com.pranit.helpdesk.domain.Role;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<AppUser, Long> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select u from AppUser u where u.id = :id")
  Optional<AppUser> findForUpdate(@Param("id") Long id);

  Optional<AppUser> findByUsernameIgnoreCase(String username);

  Optional<AppUser> findByEmailIgnoreCase(String email);

  interface SupportMember {
    Long getId();

    String getName();

    Role getRole();
  }

  List<SupportMember> findByDemoAndActiveTrueOrderById(boolean demo);

  interface DirectoryEntry {
    String getUsername();

    String getEmail();
  }

  @Query(
      """
      select u.username as username, u.email as email from AppUser u
      where u.demo = true and u.active = true and u.email like '%@example.com'
      """)
  List<DirectoryEntry> findPublicDemoAddresses();
}
