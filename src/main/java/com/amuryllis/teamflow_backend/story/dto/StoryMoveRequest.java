package com.amuryllis.teamflow_backend.story.dto;

import com.amuryllis.teamflow_backend.story.enums.StoryStatus;
import jakarta.validation.constraints.NotNull;

/** The story goes right after `afterId`, or first when it is null. */
public record StoryMoveRequest(@NotNull StoryStatus status, Long afterId) {}
