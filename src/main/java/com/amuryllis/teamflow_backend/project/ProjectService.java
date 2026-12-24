package com.amuryllis.teamflow_backend.project;

import com.amuryllis.teamflow_backend.auth.CurrentUser;
import com.amuryllis.teamflow_backend.project.dto.ProjectRequest;
import com.amuryllis.teamflow_backend.workspace.Workspace;
import com.amuryllis.teamflow_backend.workspace.WorkspaceService;
import java.util.List;
import java.util.NoSuchElementException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProjectService {

  private final ProjectRepository projectRepository;
  private final WorkspaceService workspaceService;
  private final CurrentUser currentUser;

  public ProjectService(
      ProjectRepository projectRepository,
      WorkspaceService workspaceService,
      CurrentUser currentUser) {
    this.projectRepository = projectRepository;
    this.workspaceService = workspaceService;
    this.currentUser = currentUser;
  }

  @Transactional(readOnly = true)
  public List<Project> listByWorkspace(Long workspaceId) {
    Workspace workspace = workspaceService.get(workspaceId);
    return projectRepository.findByWorkspaceId(workspace.getId());
  }

  @Transactional
  public Project create(ProjectRequest request) {
    Workspace workspace = workspaceService.get(request.workspaceId());

    Project project = new Project(workspace, request.name());
    return projectRepository.save(project);
  }

  @Transactional(readOnly = true)
  public Project get(Long id) {
    return projectRepository
        .findForMember(id, currentUser.username())
        .orElseThrow(() -> new NoSuchElementException("Project not found: " + id));
  }
}
