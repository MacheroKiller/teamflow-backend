package com.amuryllis.teamflow_backend.account.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record EmailRequest(
    @Schema(example = "maya@example.com") @NotNull @Email String email,
    @Schema(example = "a long password") @NotBlank String currentPassword) {

  /** With its logs on, Spring writes what it reads: neither of them must be there. */
  @Override
  public String toString() {
    return "EmailRequest[hidden]";
  }
}
