package com.amuryllis.teamflow_backend.story.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record StoryEditRequest(
    @Schema(
            example = "2",
            description = "The one that was read. If the story has another by now, it answers 409")
        @NotNull
        Long version,
    @Schema(example = "Retry failed payment webhooks") @NotBlank @Size(max = 200) String title,
    @Schema(example = "Back off for up to 24 hours, then alert the on-call engineer.")
        @Size(max = 5000)
        String description,
    @Schema(example = "3", description = "Null leaves it without anybody") Long assigneeId) {}
