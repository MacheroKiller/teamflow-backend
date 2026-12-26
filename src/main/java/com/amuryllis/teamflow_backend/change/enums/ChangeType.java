package com.amuryllis.teamflow_backend.change.enums;

public enum ChangeType {
  CREATED,
  PROPOSED,
  ACCEPTED,
  DISCARDED,
  EDITED,
  /** To another column, or between a sprint and the backlog. */
  MOVED,
  /** Inside its column. The history of a story leaves it out. */
  REORDERED,
  ARCHIVED,
  RESTORED,
  UNDONE,

  SPRINT_CREATED,
  SPRINT_EDITED,
  SPRINT_STARTED,
  SPRINT_FINISHED,
  SPRINT_DELETED,
  PROJECT_CREATED,
  PROJECT_RENAMED
}
