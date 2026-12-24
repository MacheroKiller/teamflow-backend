package com.amuryllis.teamflow_backend.story.dto;

import com.amuryllis.teamflow_backend.story.enums.StoryStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

public record StoryMoveRequest(
    @Schema(example = "IN_PROGRESS") @NotNull StoryStatus status,
    @Schema(example = "41", description = "The story goes right after this one. Null: first")
        Long afterId) {}
