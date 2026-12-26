package com.amuryllis.teamflow_backend.project.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ProjectNameRequest(
    @Schema(example = "Checkout platform") @NotBlank @Size(max = 120) String name) {}
