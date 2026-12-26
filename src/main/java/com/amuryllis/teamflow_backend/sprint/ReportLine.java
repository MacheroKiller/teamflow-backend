package com.amuryllis.teamflow_backend.sprint;

import com.amuryllis.teamflow_backend.story.enums.StoryStatus;
import com.amuryllis.teamflow_backend.user.AppUser;

/** A story as a report counts it. `assignee` is null when nobody has it. */
public record ReportLine(
    Long id, Integer ref, String title, StoryStatus status, AppUser assignee) {}
