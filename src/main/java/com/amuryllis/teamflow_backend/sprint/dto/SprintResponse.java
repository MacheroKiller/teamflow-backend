package com.amuryllis.teamflow_backend.sprint.dto;

import com.amuryllis.teamflow_backend.sprint.Sprint;
import java.time.LocalDate;

public record SprintResponse(Long id, String name, LocalDate startsOn, LocalDate endsOn) {
  public static SprintResponse from(Sprint sprint) {
    return new SprintResponse(
        sprint.getId(), sprint.getName(), sprint.getStartsOn(), sprint.getEndsOn());
  }
}
