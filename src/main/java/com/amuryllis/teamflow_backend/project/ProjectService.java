package com.amuryllis.teamflow_backend.project;

import com.amuryllis.teamflow_backend.account.AccountLimits;
import com.amuryllis.teamflow_backend.auth.CurrentUser;
import com.amuryllis.teamflow_backend.change.ChangeLog;
import com.amuryllis.teamflow_backend.change.ChangeRepository;
import com.amuryllis.teamflow_backend.change.FieldChange;
import com.amuryllis.teamflow_backend.change.dto.ChangeResponse;
import com.amuryllis.teamflow_backend.change.enums.ChangeType;
import com.amuryllis.teamflow_backend.error.NotFoundException;
import com.amuryllis.teamflow_backend.project.dto.ProjectOverviewResponse;
import com.amuryllis.teamflow_backend.project.dto.ProjectRequest;
import com.amuryllis.teamflow_backend.project.dto.ProjectResponse;
import com.amuryllis.teamflow_backend.sprint.SprintRepository;
import com.amuryllis.teamflow_backend.sprint.dto.SprintResponse;
import com.amuryllis.teamflow_backend.user.dto.UserResponse;
import com.amuryllis.teamflow_backend.workspace.Workspace;
import com.amuryllis.teamflow_backend.workspace.WorkspaceMemberRepository;
import com.amuryllis.teamflow_backend.workspace.WorkspaceService;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProjectService {

  private final ProjectRepository projectRepository;
  private final SprintRepository sprintRepository;
  private final WorkspaceService workspaceService;
  private final CurrentUser currentUser;
  private final WorkspaceMemberRepository memberRepository;
  private final ChangeRepository changeRepository;
  private final ChangeLog changeLog;
  private final ApplicationEventPublisher events;
  private final AccountLimits limits;

  public ProjectService(
      ProjectRepository projectRepository,
      SprintRepository sprintRepository,
      WorkspaceService workspaceService,
      CurrentUser currentUser,
      WorkspaceMemberRepository memberRepository,
      ChangeRepository changeRepository,
      ChangeLog changeLog,
      ApplicationEventPublisher events,
      AccountLimits limits) {
    this.projectRepository = projectRepository;
    this.sprintRepository = sprintRepository;
    this.workspaceService = workspaceService;
    this.currentUser = currentUser;
    this.memberRepository = memberRepository;
    this.changeRepository = changeRepository;
    this.changeLog = changeLog;
    this.events = events;
    this.limits = limits;
  }

  /** Of every workspace of the user when `workspaceId` is null. */
  @Transactional(readOnly = true)
  public Page<Project> list(Long workspaceId, Pageable pageable) {
    if (workspaceId != null) {
      workspaceService.get(workspaceId);
    }
    return projectRepository.findAllForMember(currentUser.username(), workspaceId, pageable);
  }

  /** Every project of the user, with its open sprints and its people. */
  @Transactional(readOnly = true)
  public Page<ProjectOverviewResponse> overview(Pageable pageable) {
    Page<Project> projects = list(null, pageable);
    Map<Long, List<SprintResponse>> sprints =
        sprintRepository.findOpen(projects.stream().map(Project::getId).toList()).stream()
            .collect(
                Collectors.groupingBy(
                    sprint -> sprint.getProject().getId(),
                    Collectors.mapping(SprintResponse::from, Collectors.toList())));
    Map<Long, List<UserResponse>> members =
        projects.stream()
            .map(project -> project.getWorkspace().getId())
            .distinct()
            .collect(Collectors.toMap(Function.identity(), this::membersOf));
    return projects.map(
        project ->
            new ProjectOverviewResponse(
                ProjectResponse.from(project),
                sprints.getOrDefault(project.getId(), List.of()),
                members.get(project.getWorkspace().getId())));
  }

  private List<UserResponse> membersOf(Long workspaceId) {
    return memberRepository.findUsers(workspaceId).stream().map(UserResponse::from).toList();
  }

  /** It starts without sprints: a person creates the first one. */
  @Transactional
  public Project create(ProjectRequest request) {
    currentUser.requireNotAssistant();
    Workspace workspace = workspaceService.get(request.workspaceId());
    limits.checkProjects(workspace.getId());

    Project project = projectRepository.save(new Project(workspace, request.name().strip()));
    record(project, ChangeType.PROJECT_CREATED, List.of());
    return project;
  }

  @Transactional
  public Project rename(Long id, String newName) {
    currentUser.requireNotAssistant();
    projectRepository.lock(id);
    Project project = get(id);
    FieldChange name = FieldChange.of(FieldChange.NAME, project.getName(), newName.strip());
    if (name.differs()) {
      project.rename(name.to());
      record(project, ChangeType.PROJECT_RENAMED, List.of(name));
    }
    return project;
  }

  /** What happened to it and to its sprints, the newest first. Each story has its own history. */
  @Transactional(readOnly = true)
  public Page<ChangeResponse> history(Long id, Pageable pageable) {
    get(id);
    return changeRepository.findProjectHistory(id, pageable).map(ChangeResponse::from);
  }

  private void record(Project project, ChangeType type, List<FieldChange> fields) {
    changeLog.record(changeLog.author(), project.getId(), project.getName(), type, fields);
    events.publishEvent(new ProjectsChanged(project.getWorkspace().getId()));
  }

  @Transactional(readOnly = true)
  public Project get(Long id) {
    return projectRepository
        .findForMember(id, currentUser.username())
        .orElseThrow(() -> new NotFoundException("Project", id));
  }
}
