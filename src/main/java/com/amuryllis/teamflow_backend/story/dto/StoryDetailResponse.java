package com.amuryllis.teamflow_backend.story.dto;

import com.amuryllis.teamflow_backend.project.dto.ProjectResponse;
import com.amuryllis.teamflow_backend.sprint.dto.SprintResponse;
import com.amuryllis.teamflow_backend.user.dto.UserResponse;
import java.util.List;

/** A story with what is needed to change it. `sprint` is the active one, or null. */
public record StoryDetailResponse(
    StoryResponse story,
    ProjectResponse project,
    SprintResponse sprint,
    List<UserResponse> members) {}
