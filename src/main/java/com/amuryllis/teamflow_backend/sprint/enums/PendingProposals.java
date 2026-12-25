package com.amuryllis.teamflow_backend.sprint.enums;

/** What happens to the proposals that nobody decided when their sprint finishes. */
public enum PendingProposals {
  /** They go on waiting, where the unfinished stories go. */
  KEEP,
  DISCARD
}
