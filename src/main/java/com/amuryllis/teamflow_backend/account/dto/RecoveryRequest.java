package com.amuryllis.teamflow_backend.account.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

public record RecoveryRequest(
    @Schema(example = "maya@example.com") @NotNull @Email String email) {

  /** With its logs on, Spring writes what it reads: the email must not be there. */
  @Override
  public String toString() {
    return "RecoveryRequest[hidden]";
  }
}
