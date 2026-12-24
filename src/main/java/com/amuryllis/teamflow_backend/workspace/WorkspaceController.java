package com.amuryllis.teamflow_backend.workspace;

import com.amuryllis.teamflow_backend.workspace.dto.WorkspaceRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/workspaces")
public class WorkspaceController {

  private final WorkspaceService workspaceService;

  public WorkspaceController(WorkspaceService workspaceService) {
    this.workspaceService = workspaceService;
  }

  @GetMapping
  public List<Workspace> listAll() {
    return workspaceService.list();
  }

  @GetMapping("/{id}")
  public Workspace getById(@PathVariable Long id) {
    return workspaceService.get(id);
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public Workspace create(@Valid @RequestBody WorkspaceRequest request) {
    return workspaceService.create(request.name());
  }
}
