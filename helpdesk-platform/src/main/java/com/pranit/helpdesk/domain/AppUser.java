package com.pranit.helpdesk.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(
    name = "app_users",
    uniqueConstraints = {
      @UniqueConstraint(name = "uk_user_email", columnNames = "email"),
      @UniqueConstraint(name = "uk_user_username", columnNames = "username")
    })
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AppUser {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false)
  private String name;

  @Column(nullable = false, length = 64)
  private String username;

  @Column(length = 254)
  private String email;

  @Column(nullable = false)
  private boolean demo;

  @Column(nullable = false)
  private String passwordHash;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private Role role;

  @Column(nullable = false)
  private boolean active = true;

  @Column(nullable = false, updatable = false)
  private Instant createdAt = Instant.now();

  public AppUser(String name, String email, String passwordHash, Role role) {
    this(name, email.toLowerCase(java.util.Locale.ROOT), email, passwordHash, role, false);
  }

  public AppUser(
      String name, String username, String email, String passwordHash, Role role, boolean demo) {
    this.name = name;
    this.username = username;
    this.demo = demo;
    this.email = email;
    this.passwordHash = passwordHash;
    this.role = role;
  }

  public void addEmail(String address) {
    this.email = address;
  }
}
