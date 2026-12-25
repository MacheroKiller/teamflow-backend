package com.amuryllis.teamflow_backend.project.dto;

import com.amuryllis.teamflow_backend.sprint.dto.SprintResponse;
import com.amuryllis.teamflow_backend.user.dto.UserResponse;
import java.util.List;

/** A project with the ids that are needed to work on it. `sprint` is the active one, or null. */
public record ProjectOverviewResponse(
    ProjectResponse project, SprintResponse sprint, List<UserResponse> members) {}
