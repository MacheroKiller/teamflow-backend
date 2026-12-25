package com.amuryllis.teamflow_backend.sprint.dto;

import com.amuryllis.teamflow_backend.project.dto.ProjectResponse;
import com.amuryllis.teamflow_backend.sprint.ReportLine;
import com.amuryllis.teamflow_backend.story.enums.StoryStatus;
import com.amuryllis.teamflow_backend.user.dto.UserResponse;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** How a sprint is going. Archived stories do not count. */
public record SprintReportResponse(
    SprintResponse sprint,
    ProjectResponse project,
    StoryCounts totals,
    @Schema(description = "By name. The stories that nobody has, last") List<ByAssignee> byAssignee,
    @Schema(description = "The finished stories") List<ReportStory> done,
    @Schema(
            description =
                "The rest: first what is in progress. Of a finished sprint, what it left unfinished,"
                    + " as it was then")
        List<ReportStory> pending) {

  public record ByAssignee(
      @Schema(description = "Null for the stories that nobody has", nullable = true)
          UserResponse assignee,
      StoryCounts totals) {}

  public record ReportStory(
      @Schema(example = "42") Long id,
      @Schema(example = "12", description = "The number that people see") Integer ref,
      @Schema(example = "Retry failed payment webhooks") String title,
      @Schema(example = "IN_PROGRESS") StoryStatus status,
      @Schema(example = "3", description = "Null when nobody has it") Long assigneeId) {

    public static ReportStory from(ReportLine story) {
      return new ReportStory(
          story.id(),
          story.ref(),
          story.title(),
          story.status(),
          story.assignee() == null ? null : story.assignee().getId());
    }
  }
}
