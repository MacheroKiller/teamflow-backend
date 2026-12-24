package com.amuryllis.teamflow_backend.board.dto;

import com.amuryllis.teamflow_backend.project.dto.ProjectResponse;
import com.amuryllis.teamflow_backend.sprint.dto.SprintResponse;
import com.amuryllis.teamflow_backend.story.dto.StoryResponse;
import com.amuryllis.teamflow_backend.user.dto.UserResponse;
import java.util.List;

/** Stories come in the order of their column. `sprint` is null when none is active. */
public record BoardResponse(
    ProjectResponse project,
    SprintResponse sprint,
    List<StoryResponse> stories,
    List<UserResponse> members) {}
