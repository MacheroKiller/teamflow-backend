package com.amuryllis.teamflow_backend.workspace.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record WorkspaceRequest(
    @Schema(example = "Northwind") @NotBlank @Size(max = 120) String name) {}
