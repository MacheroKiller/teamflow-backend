package com.amuryllis.teamflow_backend.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.Getter;

@Entity
@Table(name = "app_users")
@Getter
public class AppUser {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, unique = true, length = 60)
  private String username;

  @Column(name = "password_hash", nullable = false)
  private String passwordHash;

  /** Optional: the username is shown when it is missing. */
  @Column(name = "display_name", length = 120)
  private String displayName;

  @Column(name = "created_at", nullable = false)
  private OffsetDateTime createdAt;

  /** Only the web sessions of this version work. */
  @Column(name = "session_version", nullable = false)
  private int sessionVersion;

  /** The confirmed one, in lower case. Private: no answer about a user has it. */
  @Column(length = 254)
  private String email;

  /** The one that waits for its code. Several accounts can wait for the same. */
  @Column(name = "pending_email", length = 254)
  private String pendingEmail;

  protected AppUser() {}

  public AppUser(String username, String passwordHash) {
    this.username = username;
    this.passwordHash = passwordHash;
    this.createdAt = OffsetDateTime.now();
  }

  public AppUser(String username, String displayName, String passwordHash) {
    this(username, passwordHash);
    this.displayName = displayName;
  }

  /** The sessions that were open stop working. */
  public void changePassword(String newHash) {
    this.passwordHash = newHash;
    this.sessionVersion++;
  }

  public void askForEmail(String newEmail) {
    this.pendingEmail = newEmail;
  }

  /** Returns the one from before, or null. */
  public String confirmEmail() {
    String previous = email;
    this.email = pendingEmail;
    this.pendingEmail = null;
    return previous;
  }
}
