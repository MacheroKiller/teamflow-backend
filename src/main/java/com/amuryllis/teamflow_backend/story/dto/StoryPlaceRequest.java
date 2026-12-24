package com.amuryllis.teamflow_backend.story.dto;

import com.amuryllis.teamflow_backend.story.enums.StoryStatus;
import io.swagger.v3.oas.annotations.media.Schema;

public record StoryPlaceRequest(
    @Schema(example = "14", description = "Null is the backlog, where every story is TODO")
        Long sprintId,
    @Schema(example = "TODO", description = "TODO when it is missing") StoryStatus status) {}
