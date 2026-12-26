package com.amuryllis.teamflow_backend.account.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record EmailResponse(
    @Schema(
            example = "maya@example.com",
            description = "The confirmed one, which can recover the password. Null without one")
        String email,
    @Schema(
            example = "maya.chen@example.com",
            description = "The one that waits for its code. Null when none does")
        String pendingEmail,
    @Schema(example = "true", description = "Whether this server sends emails")
        boolean available) {

  /** With its logs on, Spring writes what it answers: the email must not be there. */
  @Override
  public String toString() {
    return "EmailResponse[hidden]";
  }
}
