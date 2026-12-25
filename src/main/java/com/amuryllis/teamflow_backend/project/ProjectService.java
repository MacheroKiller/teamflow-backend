package com.amuryllis.teamflow_backend.project;

import com.amuryllis.teamflow_backend.auth.CurrentUser;
import com.amuryllis.teamflow_backend.error.NotFoundException;
import com.amuryllis.teamflow_backend.project.dto.ProjectOverviewResponse;
import com.amuryllis.teamflow_backend.project.dto.ProjectRequest;
import com.amuryllis.teamflow_backend.project.dto.ProjectResponse;
import com.amuryllis.teamflow_backend.sprint.Sprint;
import com.amuryllis.teamflow_backend.sprint.SprintRepository;
import com.amuryllis.teamflow_backend.sprint.dto.SprintResponse;
import com.amuryllis.teamflow_backend.sprint.enums.SprintStatus;
import com.amuryllis.teamflow_backend.user.dto.UserResponse;
import com.amuryllis.teamflow_backend.workspace.Workspace;
import com.amuryllis.teamflow_backend.workspace.WorkspaceMemberRepository;
import com.amuryllis.teamflow_backend.workspace.WorkspaceService;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProjectService {

  private static final String FIRST_SPRINT_NAME = "Sprint 1";

  private final ProjectRepository projectRepository;
  private final SprintRepository sprintRepository;
  private final WorkspaceService workspaceService;
  private final CurrentUser currentUser;
  private final WorkspaceMemberRepository memberRepository;

  public ProjectService(
      ProjectRepository projectRepository,
      SprintRepository sprintRepository,
      WorkspaceService workspaceService,
      CurrentUser currentUser,
      WorkspaceMemberRepository memberRepository) {
    this.projectRepository = projectRepository;
    this.sprintRepository = sprintRepository;
    this.workspaceService = workspaceService;
    this.currentUser = currentUser;
    this.memberRepository = memberRepository;
  }

  /** Of every workspace of the user when `workspaceId` is null. */
  @Transactional(readOnly = true)
  public Page<Project> list(Long workspaceId, Pageable pageable) {
    if (workspaceId != null) {
      workspaceService.get(workspaceId);
    }
    return projectRepository.findAllForMember(currentUser.username(), workspaceId, pageable);
  }

  /** Every project of the user, with its active sprint and its people. */
  @Transactional(readOnly = true)
  public Page<ProjectOverviewResponse> overview(Pageable pageable) {
    Page<Project> projects = list(null, pageable);
    Map<Long, SprintResponse> sprints =
        sprintRepository
            .findByProjectIdInAndStatus(
                projects.stream().map(Project::getId).toList(), SprintStatus.ACTIVE)
            .stream()
            .collect(
                Collectors.toMap(sprint -> sprint.getProject().getId(), SprintResponse::from));
    Map<Long, List<UserResponse>> members =
        projects.stream()
            .map(project -> project.getWorkspace().getId())
            .distinct()
            .collect(Collectors.toMap(Function.identity(), this::membersOf));
    return projects.map(
        project ->
            new ProjectOverviewResponse(
                ProjectResponse.from(project),
                sprints.get(project.getId()),
                members.get(project.getWorkspace().getId())));
  }

  private List<UserResponse> membersOf(Long workspaceId) {
    return memberRepository.findUsers(workspaceId).stream().map(UserResponse::from).toList();
  }

  /** It starts with an active sprint, so its board can be used right away. */
  @Transactional
  public Project create(ProjectRequest request) {
    Workspace workspace = workspaceService.get(request.workspaceId());

    Project project = projectRepository.save(new Project(workspace, request.name()));
    sprintRepository.save(new Sprint(project, FIRST_SPRINT_NAME, SprintStatus.ACTIVE));
    return project;
  }

  @Transactional(readOnly = true)
  public Project get(Long id) {
    return projectRepository
        .findForMember(id, currentUser.username())
        .orElseThrow(() -> new NotFoundException("Project", id));
  }
}
