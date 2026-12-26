package com.amuryllis.teamflow_backend.account.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record RecoveryPasswordRequest(
    @Schema(example = "maya@example.com") @NotNull @Email String email,
    @Schema(example = "042917", description = "The 6 digits of the email")
        @NotNull
        @Pattern(regexp = "[0-9]{6}", message = "must have 6 digits")
        String code,
    @Schema(
            example = "a longer password",
            description = "From 10 characters to 72 bytes, and not one of the most common")
        @NotNull
        String newPassword,
    @Schema(example = "false", description = "Also revokes every API token of the user")
        Boolean revokeTokens) {

  /** With its logs on, Spring writes what it reads: none of it must be there. */
  @Override
  public String toString() {
    return "RecoveryPasswordRequest[hidden]";
  }
}
