package com.amuryllis.teamflow_backend.account.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SignUpRequest(
    @Schema(example = "Maya Chen") @NotBlank @Size(max = 60) String displayName,
    @Schema(example = "maya", description = "Unique, whatever its capitals")
        @NotNull
        @Pattern(
            regexp = "[A-Za-z0-9][A-Za-z0-9._-]{2,29}",
            message =
                "must have 3 to 30 letters, digits, dots, hyphens or underscores, and start with a"
                    + " letter or a digit")
        String username,
    @Schema(
            example = "a long password",
            description = "From 10 characters to 72 bytes, and not one of the most common")
        @NotNull
        String password,
    @Schema(
            example = "maya@example.com",
            description =
                "Optional. It gets a code to confirm it, and once confirmed it can recover the"
                    + " password. The answer never tells whether another account has it")
        @Email
        String email) {

  /** With its logs on, Spring writes what it reads: the password must not be there. */
  @Override
  public String toString() {
    return "SignUpRequest[username=" + username + "]";
  }
}
