package com.amuryllis.teamflow_backend.project;

import com.amuryllis.teamflow_backend.board.BoardService;
import com.amuryllis.teamflow_backend.board.dto.BoardResponse;
import com.amuryllis.teamflow_backend.project.dto.ProjectRequest;
import com.amuryllis.teamflow_backend.project.dto.ProjectResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/projects")
public class ProjectController {

  private final ProjectService projectService;
  private final BoardService boardService;

  public ProjectController(ProjectService projectService, BoardService boardService) {
    this.projectService = projectService;
    this.boardService = boardService;
  }

  @GetMapping
  public List<ProjectResponse> list(@RequestParam(required = false) Long workspaceId) {
    List<Project> projects =
        workspaceId == null ? projectService.list() : projectService.listByWorkspace(workspaceId);
    return projects.stream().map(ProjectResponse::from).toList();
  }

  @GetMapping("/{id}/board")
  public BoardResponse board(@PathVariable Long id) {
    return boardService.get(id);
  }

  @GetMapping("/{id}/backlog")
  public BoardResponse backlog(@PathVariable Long id) {
    return boardService.getBacklog(id);
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public ProjectResponse create(@Valid @RequestBody ProjectRequest request) {
    return ProjectResponse.from(projectService.create(request));
  }
}
