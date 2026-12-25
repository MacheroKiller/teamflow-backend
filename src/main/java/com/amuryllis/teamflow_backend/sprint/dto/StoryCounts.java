package com.amuryllis.teamflow_backend.sprint.dto;

import com.amuryllis.teamflow_backend.sprint.ReportLine;
import com.amuryllis.teamflow_backend.sprint.SprintCount;
import com.amuryllis.teamflow_backend.story.enums.StoryStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.function.ToLongFunction;

public record StoryCounts(
    @Schema(example = "2") long total,
    @Schema(example = "0") long todo,
    @Schema(example = "1") long inProgress,
    @Schema(example = "1") long done) {

  public static StoryCounts of(List<ReportLine> stories) {
    return of(status -> stories.stream().filter(story -> story.status() == status).count());
  }

  /** Without the proposals. */
  static StoryCounts sum(List<SprintCount> counts) {
    return of(
        status ->
            counts.stream()
                .filter(count -> count.status() == status)
                .mapToLong(count -> count.stories() - count.proposals())
                .sum());
  }

  private static StoryCounts of(ToLongFunction<StoryStatus> count) {
    long todo = count.applyAsLong(StoryStatus.TODO);
    long inProgress = count.applyAsLong(StoryStatus.IN_PROGRESS);
    long done = count.applyAsLong(StoryStatus.DONE);
    return new StoryCounts(todo + inProgress + done, todo, inProgress, done);
  }
}
