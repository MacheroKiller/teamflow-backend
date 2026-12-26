package com.amuryllis.teamflow_backend.account.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record CodeRequest(
    @Schema(example = "042917", description = "The 6 digits of the email")
        @NotNull
        @Pattern(regexp = "[0-9]{6}", message = "must have 6 digits")
        String code) {

  /** With its logs on, Spring writes what it reads: the code must not be there. */
  @Override
  public String toString() {
    return "CodeRequest[hidden]";
  }
}
