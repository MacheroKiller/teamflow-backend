package com.amuryllis.teamflow_backend.board;

import com.amuryllis.teamflow_backend.auth.CurrentUser;
import com.amuryllis.teamflow_backend.board.dto.BoardResponse;
import com.amuryllis.teamflow_backend.change.ChangeRepository;
import com.amuryllis.teamflow_backend.error.NotFoundException;
import com.amuryllis.teamflow_backend.project.Project;
import com.amuryllis.teamflow_backend.project.ProjectService;
import com.amuryllis.teamflow_backend.project.dto.ProjectResponse;
import com.amuryllis.teamflow_backend.sprint.Sprint;
import com.amuryllis.teamflow_backend.sprint.SprintRepository;
import com.amuryllis.teamflow_backend.sprint.dto.SprintResponse;
import com.amuryllis.teamflow_backend.story.Story;
import com.amuryllis.teamflow_backend.story.StoryRepository;
import com.amuryllis.teamflow_backend.story.dto.StoryResponse;
import com.amuryllis.teamflow_backend.user.dto.UserResponse;
import com.amuryllis.teamflow_backend.workspace.WorkspaceMemberRepository;
import java.util.List;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BoardService {

  private final ProjectService projectService;
  private final SprintRepository sprintRepository;
  private final StoryRepository storyRepository;
  private final WorkspaceMemberRepository memberRepository;
  private final ChangeRepository changeRepository;
  private final CurrentUser currentUser;

  public BoardService(
      ProjectService projectService,
      SprintRepository sprintRepository,
      StoryRepository storyRepository,
      WorkspaceMemberRepository memberRepository,
      ChangeRepository changeRepository,
      CurrentUser currentUser) {
    this.projectService = projectService;
    this.sprintRepository = sprintRepository;
    this.storyRepository = storyRepository;
    this.memberRepository = memberRepository;
    this.changeRepository = changeRepository;
    this.currentUser = currentUser;
  }

  @Transactional(readOnly = true)
  public BoardResponse get(Long projectId) {
    return response(
        projectId,
        sprint -> sprint == null ? List.of() : storyRepository.findBoard(sprint.getId()));
  }

  @Transactional(readOnly = true)
  public BoardResponse getBacklog(Long projectId) {
    return response(projectId, sprint -> storyRepository.findBacklog(projectId));
  }

  /** The stories of one sprint, which can be any of the project. */
  @Transactional(readOnly = true)
  public BoardResponse getSprint(Long sprintId) {
    Sprint sprint =
        sprintRepository
            .findForMember(sprintId, currentUser.username())
            .orElseThrow(() -> new NotFoundException("Sprint", sprintId));
    return response(sprint.getProject().getId(), active -> storyRepository.findBoard(sprintId));
  }

  private BoardResponse response(Long projectId, Function<Sprint, List<Story>> stories) {
    Project project = projectService.get(projectId);
    // Before the stories: a change in between is read twice, never missed.
    long lastChange = changeRepository.findLastId(projectId);
    List<Sprint> open = sprintRepository.findOpen(List.of(projectId));
    Sprint sprint = open.stream().filter(Sprint::isActive).findFirst().orElse(null);

    return new BoardResponse(
        ProjectResponse.from(project),
        sprint == null ? null : SprintResponse.from(sprint),
        open.stream().map(SprintResponse::from).toList(),
        stories.apply(sprint).stream().map(StoryResponse::from).toList(),
        memberRepository.findUsers(project.getWorkspace().getId()).stream()
            .map(UserResponse::from)
            .toList(),
        lastChange);
  }
}
