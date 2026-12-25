package com.amuryllis.teamflow_backend.board.dto;

import com.amuryllis.teamflow_backend.project.dto.ProjectResponse;
import com.amuryllis.teamflow_backend.sprint.dto.SprintResponse;
import com.amuryllis.teamflow_backend.story.dto.StoryResponse;
import com.amuryllis.teamflow_backend.user.dto.UserResponse;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * The board or the backlog of a project, with its stories in order. `sprint` is the active one in
 * both, or null. `lastChange` is at least as old as the stories: a newer one means reading again.
 */
public record BoardResponse(
    ProjectResponse project,
    SprintResponse sprint,
    List<StoryResponse> stories,
    List<UserResponse> members,
    @Schema(example = "318", description = "The last change of the project that they include")
        long lastChange) {}
