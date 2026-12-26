package com.amuryllis.teamflow_backend.mcp.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.amuryllis.teamflow_backend.sprint.dto.StoryCounts;
import com.amuryllis.teamflow_backend.sprint.enums.SprintStatus;
import com.amuryllis.teamflow_backend.story.enums.StoryStatus;
import java.time.LocalDate;
import java.util.List;

/** `more…` count what does not fit in the lists. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record SprintReportResult(
    String project,
    Sprint sprint,
    StoryCounts totals,
    List<ByAssignee> byAssignee,
    List<Item> pending,
    int morePending,
    List<Item> done,
    int moreDone,
    String boardUrl) {

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record Sprint(
      Long id,
      String name,
      String goal,
      LocalDate startsOn,
      LocalDate endsOn,
      SprintStatus status) {}

  /** Without an id, the stories that nobody has. */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record ByAssignee(Long assigneeId, String name, StoryCounts totals) {}

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record Item(
      Long id, Integer ref, String title, StoryStatus status, Long assigneeId, String url) {}
}
