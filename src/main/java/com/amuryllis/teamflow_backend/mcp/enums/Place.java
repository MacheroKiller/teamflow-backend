package com.amuryllis.teamflow_backend.mcp.enums;

import com.amuryllis.teamflow_backend.story.dto.StoryResponse;
import com.amuryllis.teamflow_backend.story.enums.StoryStatus;

/** Where a story is, in the words of the web: the backlog or a column of the board. */
public enum Place {
  BACKLOG(StoryStatus.TODO),
  TODO(StoryStatus.TODO),
  IN_PROGRESS(StoryStatus.IN_PROGRESS),
  DONE(StoryStatus.DONE);

  private final StoryStatus status;

  Place(StoryStatus status) {
    this.status = status;
  }

  public StoryStatus status() {
    return status;
  }

  public static Place of(StoryResponse story) {
    return story.sprintId() == null ? BACKLOG : valueOf(story.status().name());
  }
}
