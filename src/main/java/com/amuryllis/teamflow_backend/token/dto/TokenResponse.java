package com.amuryllis.teamflow_backend.token.dto;

import com.amuryllis.teamflow_backend.token.PersonalAccessToken;
import com.amuryllis.teamflow_backend.token.enums.TokenKind;
import com.amuryllis.teamflow_backend.token.enums.TokenScope;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;

/** A token without its value, which nobody can read again. */
public record TokenResponse(
    @Schema(example = "7") Long id,
    @Schema(example = "ASSISTANT") TokenKind kind,
    @Schema(example = "Claude") String name,
    @Schema(example = "tf_pat_…x9Qe", description = "Its start and end, to tell it apart")
        String hint,
    @Schema(example = "READ") TokenScope scope,
    @Schema(example = "2026-12-24T09:30:00Z") OffsetDateTime createdAt,
    @Schema(example = "2027-03-24T09:30:00Z") OffsetDateTime expiresAt,
    @Schema(example = "2026-12-26T18:05:00Z", description = "Null if it was never used")
        OffsetDateTime lastUsedAt) {

  public static TokenResponse from(PersonalAccessToken token) {
    return new TokenResponse(
        token.getId(),
        token.getKind(),
        token.getName(),
        "tf_pat_…" + token.getLastCharacters(),
        token.getScope(),
        token.getCreatedAt(),
        token.getExpiresAt(),
        token.getLastUsedAt());
  }
}
