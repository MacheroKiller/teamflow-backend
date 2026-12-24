package com.amuryllis.teamflow_backend.story.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record StoryRequest(
    @NotNull Long projectId,
    @NotBlank @Size(max = 200) String title,
    @Size(max = 5000) String description,
    Long sprintId, // null = backlog
    Long assigneeId // null = nobody
    ) {}
