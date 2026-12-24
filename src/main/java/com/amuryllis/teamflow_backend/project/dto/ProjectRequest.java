package com.amuryllis.teamflow_backend.project.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ProjectRequest(
    @Schema(example = "1") @NotNull Long workspaceId,
    @Schema(example = "Checkout platform") @NotBlank @Size(max = 120) String name) {}
