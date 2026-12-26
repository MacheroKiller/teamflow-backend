package com.amuryllis.teamflow_backend.sprint.dto;

import com.amuryllis.teamflow_backend.sprint.Sprint;
import com.amuryllis.teamflow_backend.sprint.SprintCount;
import com.amuryllis.teamflow_backend.sprint.enums.SprintStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** A sprint of a list, with how much it holds. */
public record SprintSummaryResponse(
    @Schema(example = "14") Long id,
    @Schema(example = "Sprint 14") String name,
    @Schema(example = "Fewer abandoned payments", description = "Null when it has none")
        String goal,
    @Schema(example = "2026-12-14") LocalDate startsOn,
    @Schema(example = "2026-12-28") LocalDate endsOn,
    @Schema(example = "ACTIVE") SprintStatus status,
    @Schema(example = "null", nullable = true, description = "Null until it is finished")
        OffsetDateTime finishedAt,
    @Schema(description = "Of a finished sprint, also the stories that it left unfinished")
        StoryCounts totals,
    @Schema(example = "0", description = "The proposals that wait for a person. `totals` has none")
        long proposals) {

  public static SprintSummaryResponse from(Sprint sprint, List<SprintCount> counts) {
    return new SprintSummaryResponse(
        sprint.getId(),
        sprint.getName(),
        sprint.getGoal(),
        sprint.getStartsOn(),
        sprint.getEndsOn(),
        sprint.getStatus(),
        sprint.getFinishedAt(),
        StoryCounts.sum(counts),
        counts.stream().mapToLong(SprintCount::proposals).sum());
  }
}
