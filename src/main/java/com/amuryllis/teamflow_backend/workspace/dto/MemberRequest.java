package com.amuryllis.teamflow_backend.workspace.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

public record MemberRequest(
    @Schema(example = "tomas", description = "Of an account that exists, whatever its capitals")
        @NotBlank
        String username) {}
