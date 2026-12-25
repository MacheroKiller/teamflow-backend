package com.amuryllis.teamflow_backend.token;

import com.amuryllis.teamflow_backend.token.enums.TokenKind;
import com.amuryllis.teamflow_backend.token.enums.TokenScope;
import com.amuryllis.teamflow_backend.user.AppUser;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.Getter;

@Entity
@Table(name = "personal_access_tokens")
@Getter
public class PersonalAccessToken {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "user_id", nullable = false)
  private AppUser user;

  @Column(nullable = false, length = 60)
  private String name;

  @Column(name = "token_hash", nullable = false, unique = true, length = 64)
  private String tokenHash;

  @Column(name = "last_characters", nullable = false, length = 4)
  private String lastCharacters;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private TokenScope scope;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private TokenKind kind;

  @Column(name = "created_at", nullable = false)
  private OffsetDateTime createdAt;

  @Column(name = "expires_at", nullable = false)
  private OffsetDateTime expiresAt;

  @Column(name = "last_used_at")
  private OffsetDateTime lastUsedAt;

  @Column(name = "revoked_at")
  private OffsetDateTime revokedAt;

  protected PersonalAccessToken() {}

  public PersonalAccessToken(
      AppUser user,
      String name,
      String tokenHash,
      String lastCharacters,
      TokenScope scope,
      TokenKind kind,
      int expiresInDays) {
    this.user = user;
    this.name = name;
    this.tokenHash = tokenHash;
    this.lastCharacters = lastCharacters;
    this.scope = scope;
    this.kind = kind;
    this.createdAt = OffsetDateTime.now();
    this.expiresAt = this.createdAt.plusDays(expiresInDays);
  }

  /** Its row stays, to know who did what with it. */
  public void revoke() {
    this.revokedAt = OffsetDateTime.now();
  }
}
