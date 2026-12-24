package com.amuryllis.teamflow_backend.sprint.dto;

import com.amuryllis.teamflow_backend.sprint.Sprint;
import com.amuryllis.teamflow_backend.sprint.enums.SprintStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

public record SprintResponse(
    @Schema(example = "14") Long id,
    @Schema(example = "Sprint 14") String name,
    @Schema(example = "2026-12-14") LocalDate startsOn,
    @Schema(example = "2026-12-28") LocalDate endsOn,
    @Schema(example = "ACTIVE") SprintStatus status) {

  public static SprintResponse from(Sprint sprint) {
    return new SprintResponse(
        sprint.getId(),
        sprint.getName(),
        sprint.getStartsOn(),
        sprint.getEndsOn(),
        sprint.getStatus());
  }
}
