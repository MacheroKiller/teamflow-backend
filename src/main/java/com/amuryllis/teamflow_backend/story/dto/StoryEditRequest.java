package com.amuryllis.teamflow_backend.story.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** `version` is the one that was read: if the story has another by now, the edit is rejected. */
public record StoryEditRequest(
    @NotNull Long version,
    @NotBlank @Size(max = 200) String title,
    @Size(max = 5000) String description,
    Long assigneeId // null = nobody
    ) {}
