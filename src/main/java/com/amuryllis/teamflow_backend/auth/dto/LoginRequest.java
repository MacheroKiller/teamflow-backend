package com.amuryllis.teamflow_backend.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
    @Schema(example = "maya") @NotBlank String username,
    @Schema(example = "a long password") @NotBlank String password) {

  /** With its logs on, Spring writes what it reads: the password must not be there. */
  @Override
  public String toString() {
    return "LoginRequest[username=" + username + "]";
  }
}
