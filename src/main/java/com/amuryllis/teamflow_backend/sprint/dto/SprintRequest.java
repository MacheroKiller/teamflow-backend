package com.amuryllis.teamflow_backend.sprint.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record SprintRequest(
    @Schema(example = "Sprint 15") @NotBlank @Size(max = 120) String name,
    @Schema(example = "Customers can pay with store credit", description = "Optional")
        @Size(max = 500)
        String goal,
    @Schema(example = "2026-12-29", description = "Optional") LocalDate startsOn,
    @Schema(example = "2027-01-11", description = "Optional. Never before `startsOn`")
        LocalDate endsOn) {}
