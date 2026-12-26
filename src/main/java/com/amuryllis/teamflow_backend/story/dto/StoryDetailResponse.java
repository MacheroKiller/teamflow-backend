package com.amuryllis.teamflow_backend.story.dto;

import com.amuryllis.teamflow_backend.project.dto.ProjectResponse;
import com.amuryllis.teamflow_backend.sprint.dto.SprintResponse;
import com.amuryllis.teamflow_backend.user.dto.UserResponse;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * A story with what is needed to change it. `sprint` is the active one, or null. When
 * `storySprint`, the one that has the story, is closed, the story cannot change.
 */
public record StoryDetailResponse(
    StoryResponse story,
    ProjectResponse project,
    SprintResponse sprint,
    @Schema(description = "Where it can go: the active sprint first, and the planned ones")
        List<SprintResponse> openSprints,
    @Schema(description = "The sprint that has the story. Null while it is in the backlog")
        SprintResponse storySprint,
    List<UserResponse> members) {}
