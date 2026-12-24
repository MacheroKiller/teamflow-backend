package com.amuryllis.teamflow_backend.project;

import com.amuryllis.teamflow_backend.board.BoardService;
import com.amuryllis.teamflow_backend.board.dto.BoardResponse;
import com.amuryllis.teamflow_backend.page.PageQuery;
import com.amuryllis.teamflow_backend.page.PageResponse;
import com.amuryllis.teamflow_backend.project.dto.ProjectRequest;
import com.amuryllis.teamflow_backend.project.dto.ProjectResponse;
import com.amuryllis.teamflow_backend.sprint.SprintService;
import com.amuryllis.teamflow_backend.sprint.dto.SprintResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Projects", description = "With their board, their backlog and their sprints")
@RestController
@RequestMapping("/api/v1/projects")
public class ProjectController {

  private final ProjectService projectService;
  private final SprintService sprintService;
  private final BoardService boardService;

  public ProjectController(
      ProjectService projectService, SprintService sprintService, BoardService boardService) {
    this.projectService = projectService;
    this.sprintService = sprintService;
    this.boardService = boardService;
  }

  @Operation(summary = "List projects", description = "Of one workspace, or of all of them.")
  @GetMapping
  public PageResponse<ProjectResponse> listProjects(
      @Parameter(example = "1") @RequestParam(required = false) Long workspaceId,
      @Valid @ParameterObject PageQuery page) {
    return PageResponse.of(
        projectService.list(workspaceId, page.pageable()), ProjectResponse::from);
  }

  @Operation(summary = "Get a project")
  @GetMapping("/{id}")
  public ProjectResponse getProject(@Parameter(example = "1") @PathVariable Long id) {
    return ProjectResponse.from(projectService.get(id));
  }

  @Operation(
      summary = "Get the board",
      description = "Every story of the active sprint in order, with the people of the project.")
  @GetMapping("/{id}/board")
  public BoardResponse getBoard(@Parameter(example = "1") @PathVariable Long id) {
    return boardService.get(id);
  }

  @Operation(
      summary = "Get the backlog",
      description = "Every story without a sprint in order, with the people of the project.")
  @GetMapping("/{id}/backlog")
  public BoardResponse getBacklog(@Parameter(example = "1") @PathVariable Long id) {
    return boardService.getBacklog(id);
  }

  @Operation(summary = "List the sprints of a project", description = "The newest first.")
  @GetMapping("/{id}/sprints")
  public PageResponse<SprintResponse> listSprints(
      @Parameter(example = "1") @PathVariable Long id, @Valid @ParameterObject PageQuery page) {
    return PageResponse.of(sprintService.list(id, page.pageable()), SprintResponse::from);
  }

  @Operation(summary = "Create a project", description = "It starts with an active sprint.")
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public ProjectResponse createProject(@Valid @RequestBody ProjectRequest request) {
    return ProjectResponse.from(projectService.create(request));
  }
}
