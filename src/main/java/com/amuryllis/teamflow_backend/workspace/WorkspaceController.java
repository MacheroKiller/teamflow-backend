package com.amuryllis.teamflow_backend.workspace;

import com.amuryllis.teamflow_backend.page.PageQuery;
import com.amuryllis.teamflow_backend.page.PageResponse;
import com.amuryllis.teamflow_backend.workspace.dto.WorkspaceRequest;
import com.amuryllis.teamflow_backend.workspace.dto.WorkspaceResponse;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Workspaces", description = "Only the ones the user belongs to")
@RestController
@RequestMapping("/api/v1/workspaces")
public class WorkspaceController {

  private final WorkspaceService workspaceService;

  public WorkspaceController(WorkspaceService workspaceService) {
    this.workspaceService = workspaceService;
  }

  @Operation(summary = "List workspaces")
  @GetMapping
  public PageResponse<WorkspaceResponse> listWorkspaces(@Valid @ParameterObject PageQuery page) {
    return PageResponse.of(workspaceService.list(page.pageable()), WorkspaceResponse::from);
  }

  @Operation(summary = "Get a workspace")
  @GetMapping("/{id}")
  public WorkspaceResponse getWorkspace(@Parameter(example = "1") @PathVariable Long id) {
    return WorkspaceResponse.from(workspaceService.get(id));
  }

  @Operation(summary = "Create a workspace", description = "The user becomes its owner.")
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public WorkspaceResponse createWorkspace(@Valid @RequestBody WorkspaceRequest request) {
    return WorkspaceResponse.from(workspaceService.create(request.name()));
  }
}
