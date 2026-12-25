package com.amuryllis.teamflow_backend.token.dto;

import com.amuryllis.teamflow_backend.token.enums.TokenKind;
import com.amuryllis.teamflow_backend.token.enums.TokenScope;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record TokenRequest(
    @Schema(
            example = "ASSISTANT",
            defaultValue = "PROGRAM",
            description = "What an ASSISTANT creates waits until a person accepts it")
        TokenKind kind,
    @Schema(example = "Claude") @NotBlank @Size(max = 60) String name,
    @Schema(example = "READ") @NotNull TokenScope scope,
    @Schema(example = "90") @NotNull @Min(1) @Max(365) Integer expiresInDays) {

  public TokenRequest {
    kind = kind == null ? TokenKind.PROGRAM : kind;
  }
}
