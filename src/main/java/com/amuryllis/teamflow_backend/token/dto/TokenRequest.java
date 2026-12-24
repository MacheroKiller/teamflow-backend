package com.amuryllis.teamflow_backend.token.dto;

import com.amuryllis.teamflow_backend.token.enums.TokenScope;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record TokenRequest(
    @Schema(example = "Weekly report script") @NotBlank @Size(max = 60) String name,
    @Schema(example = "READ") @NotNull TokenScope scope,
    @Schema(example = "90") @NotNull @Min(1) @Max(365) Integer expiresInDays) {}
