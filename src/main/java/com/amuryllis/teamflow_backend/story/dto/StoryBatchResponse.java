package com.amuryllis.teamflow_backend.story.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

public record StoryBatchResponse(
    @Schema(
            example = "6f1c1c1e-0d8e-4a55-9a37-0a7c3b1f7a52",
            description = "With it, a person can accept or undo them all at once")
        UUID batchId,
    List<StoryResponse> stories) {}
