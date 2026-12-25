package com.amuryllis.teamflow_backend.account.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record PasswordRequest(
    @Schema(example = "a long password") @NotBlank String currentPassword,
    @Schema(
            example = "a longer password",
            description = "From 10 characters to 72 bytes, and not one of the most common")
        @NotNull
        String newPassword,
    @Schema(example = "false", description = "Also revokes every API token of the user")
        Boolean revokeTokens) {

  /** With its logs on, Spring writes what it reads: the passwords must not be there. */
  @Override
  public String toString() {
    return "PasswordRequest[revokeTokens=" + revokeTokens + "]";
  }
}
