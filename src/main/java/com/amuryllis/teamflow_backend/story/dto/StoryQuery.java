package com.amuryllis.teamflow_backend.story.dto;

import com.amuryllis.teamflow_backend.story.enums.StoryStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import java.util.List;

/** What to look for. Without any filter, every story that the user can see. */
public record StoryQuery(
    @Schema(example = "1") Long projectId,
    @Schema(example = "[\"TODO\", \"IN_PROGRESS\"]", description = "One or several")
        List<StoryStatus> status,
    @Schema(example = "active", description = "The id of a sprint, `active` or `backlog`")
        String sprint,
    @Schema(example = "me", description = "The id of a user, `me` or `none`") String assignee,
    @Schema(
            example = "false",
            defaultValue = "false",
            description = "true lists only the archived ones, the last archived first")
        Boolean archived,
    @Schema(
            example = "false",
            defaultValue = "false",
            description = "true lists only the proposals of assistants that wait for a person")
        Boolean proposed,
    @Schema(
            example = "payment",
            description = "Text of the title or the description, or the number of a story")
        @Size(max = 100)
        String search) {}
