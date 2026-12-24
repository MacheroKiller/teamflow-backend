package com.amuryllis.teamflow_backend.story.dto;

import com.amuryllis.teamflow_backend.story.enums.StoryStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

public record StoryStatusUpdateRequest(@Schema(example = "DONE") @NotNull StoryStatus status) {}
