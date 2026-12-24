package com.amuryllis.teamflow_backend.story.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record StoryAssignRequest(
    @Schema(example = "3", description = "Null leaves it without anybody") Long assigneeId) {}
