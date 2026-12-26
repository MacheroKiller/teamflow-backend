package com.amuryllis.teamflow_backend.mcp.enums;

import com.amuryllis.teamflow_backend.sprint.enums.SprintStatus;
import com.amuryllis.teamflow_backend.story.enums.StoryStatus;

/** Where a story is, in the words of the web: the backlog, a planned sprint or a column. */
public enum Place {
  BACKLOG(StoryStatus.TODO),
  PLANNED(StoryStatus.TODO),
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

  /** `sprint` is the one that has the story, or null. */
  public static Place of(StoryStatus status, SprintStatus sprint) {
    if (sprint == null) return BACKLOG;
    return sprint == SprintStatus.PLANNED ? PLANNED : valueOf(status.name());
  }
}
