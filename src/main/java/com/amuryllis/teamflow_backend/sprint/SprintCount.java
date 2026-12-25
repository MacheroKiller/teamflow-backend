package com.amuryllis.teamflow_backend.sprint;

import com.amuryllis.teamflow_backend.story.enums.StoryStatus;

/** How many stories of a sprint have a status, and how many of them are proposals. */
public record SprintCount(Long sprintId, StoryStatus status, long stories, long proposals) {}
