package com.amuryllis.teamflow_backend.legacy;

import com.amuryllis.teamflow_backend.project.ProjectService;
import com.amuryllis.teamflow_backend.project.dto.ProjectResponse;
import com.amuryllis.teamflow_backend.story.StoryService;
import com.amuryllis.teamflow_backend.story.dto.StoryResponse;
import com.amuryllis.teamflow_backend.workspace.WorkspaceService;
import com.amuryllis.teamflow_backend.workspace.dto.WorkspaceResponse;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** TEMPORARY, see LegacyPathFilter: the lists as they were, whole and without pages. */
@RestController
class LegacyListController {

  private final WorkspaceService workspaceService;
  private final ProjectService projectService;
  private final StoryService storyService;

  LegacyListController(
      WorkspaceService workspaceService, ProjectService projectService, StoryService storyService) {
    this.workspaceService = workspaceService;
    this.projectService = projectService;
    this.storyService = storyService;
  }

  @GetMapping("/api/workspaces")
  List<WorkspaceResponse> workspaces() {
    return workspaceService.list(Pageable.unpaged()).map(WorkspaceResponse::from).getContent();
  }

  @GetMapping("/api/projects")
  List<ProjectResponse> projects(@RequestParam(required = false) Long workspaceId) {
    return projectService
        .list(workspaceId, Pageable.unpaged())
        .map(ProjectResponse::from)
        .getContent();
  }

  @GetMapping("/api/stories")
  List<StoryResponse> stories(@RequestParam Long projectId) {
    return storyService.listByProject(projectId).stream().map(StoryResponse::from).toList();
  }
}
