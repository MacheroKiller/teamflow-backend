package com.amuryllis.teamflow_backend.account.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record RecoveryResponse(
    @Schema(
            example = RecoveryResponse.MESSAGE,
            description = "Always the same, whether the email has an account or not")
        String message) {

  static final String MESSAGE = "If that email belongs to an account, we sent a code";

  public static RecoveryResponse always() {
    return new RecoveryResponse(MESSAGE);
  }
}
