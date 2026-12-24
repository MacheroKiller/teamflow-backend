package com.amuryllis.teamflow_backend.sprint.dto;

import com.amuryllis.teamflow_backend.story.Story;
import com.amuryllis.teamflow_backend.story.enums.StoryStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record StoryCounts(
    @Schema(example = "2") long total,
    @Schema(example = "0") long todo,
    @Schema(example = "1") long inProgress,
    @Schema(example = "1") long done) {

  public static StoryCounts of(List<Story> stories) {
    return new StoryCounts(
        stories.size(),
        count(stories, StoryStatus.TODO),
        count(stories, StoryStatus.IN_PROGRESS),
        count(stories, StoryStatus.DONE));
  }

  private static long count(List<Story> stories, StoryStatus status) {
    return stories.stream().filter(story -> story.getStatus() == status).count();
  }
}
