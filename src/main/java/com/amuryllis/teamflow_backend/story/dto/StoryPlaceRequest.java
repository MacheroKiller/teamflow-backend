package com.amuryllis.teamflow_backend.story.dto;

import com.amuryllis.teamflow_backend.story.enums.StoryStatus;

/** Null `sprintId` = backlog, where every story is TODO. Without `status`, TODO. */
public record StoryPlaceRequest(Long sprintId, StoryStatus status) {}
