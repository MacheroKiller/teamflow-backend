package com.amuryllis.teamflow_backend.board.dto;

import com.amuryllis.teamflow_backend.project.dto.ProjectResponse;
import com.amuryllis.teamflow_backend.sprint.dto.SprintResponse;
import com.amuryllis.teamflow_backend.story.dto.StoryResponse;
import com.amuryllis.teamflow_backend.user.dto.UserResponse;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * The board or the backlog of a project, or one of its sprints, with its stories in order. `sprint`
 * is always the active one, or null. `lastChange` is at least as old as the stories: a newer one
 * means reading again.
 */
public record BoardResponse(
    ProjectResponse project,
    SprintResponse sprint,
    @Schema(description = "Where a story can go: the active sprint first, and the planned ones")
        List<SprintResponse> openSprints,
    List<StoryResponse> stories,
    List<UserResponse> members,
    @Schema(example = "318", description = "The last change of the project that they include")
        long lastChange) {}
