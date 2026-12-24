package com.amuryllis.teamflow_backend.story;

import com.amuryllis.teamflow_backend.auth.CurrentUser;
import com.amuryllis.teamflow_backend.error.NotFoundException;
import com.amuryllis.teamflow_backend.page.PageQuery;
import com.amuryllis.teamflow_backend.project.Project;
import com.amuryllis.teamflow_backend.project.ProjectRepository;
import com.amuryllis.teamflow_backend.project.ProjectService;
import com.amuryllis.teamflow_backend.project.dto.ProjectResponse;
import com.amuryllis.teamflow_backend.sprint.Sprint;
import com.amuryllis.teamflow_backend.sprint.SprintRepository;
import com.amuryllis.teamflow_backend.sprint.dto.SprintResponse;
import com.amuryllis.teamflow_backend.sprint.enums.SprintStatus;
import com.amuryllis.teamflow_backend.story.dto.StoryDetailResponse;
import com.amuryllis.teamflow_backend.story.dto.StoryEditRequest;
import com.amuryllis.teamflow_backend.story.dto.StoryQuery;
import com.amuryllis.teamflow_backend.story.dto.StoryRequest;
import com.amuryllis.teamflow_backend.story.dto.StoryResponse;
import com.amuryllis.teamflow_backend.story.enums.StoryStatus;
import com.amuryllis.teamflow_backend.user.AppUser;
import com.amuryllis.teamflow_backend.user.dto.UserResponse;
import com.amuryllis.teamflow_backend.workspace.WorkspaceMemberRepository;
import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.ToIntFunction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StoryService {

  private final StoryRepository storyRepository;
  private final ProjectService projectService;
  private final ProjectRepository projectRepository;
  private final SprintRepository sprintRepository;
  private final WorkspaceMemberRepository memberRepository;
  private final CurrentUser currentUser;
  private final EntityManager entityManager;

  public StoryService(
      StoryRepository storyRepository,
      ProjectService projectService,
      ProjectRepository projectRepository,
      SprintRepository sprintRepository,
      WorkspaceMemberRepository memberRepository,
      CurrentUser currentUser,
      EntityManager entityManager) {
    this.storyRepository = storyRepository;
    this.projectService = projectService;
    this.projectRepository = projectRepository;
    this.sprintRepository = sprintRepository;
    this.memberRepository = memberRepository;
    this.currentUser = currentUser;
    this.entityManager = entityManager;
  }

  @Transactional(readOnly = true)
  public List<Story> listByProject(Long projectId) {
    Project project = projectService.get(projectId);
    return storyRepository.findByProjectId(project.getId());
  }

  /** The newest first; of the archived ones, the last that was archived. */
  @Transactional(readOnly = true)
  public Page<Story> search(StoryQuery filters, PageQuery page) {
    if (filters.projectId() != null) {
      projectService.get(filters.projectId());
    }
    String username = currentUser.username();
    Sort newest = Sort.by(Sort.Direction.DESC, "id");
    Sort sort =
        Boolean.TRUE.equals(filters.archived())
            ? Sort.by(Sort.Direction.DESC, "archivedAt").and(newest)
            : newest;
    return storyRepository.findAll(
        StorySpecifications.visibleTo(username)
            .and(StorySpecifications.matching(filters, username)),
        page.pageable(sort));
  }

  @Transactional
  public Story create(StoryRequest request) {
    Project project = projectService.get(request.projectId());
    Sprint sprint = request.sprintId() == null ? null : sprint(project, request.sprintId());

    Story story = new Story(project, request.title().strip(), request.description());
    if (request.assigneeId() != null) {
      story.assignTo(member(project, request.assigneeId()));
    }

    projectRepository.lock(project.getId());
    story.placeAt(sprint, column(story, sprint, StoryStatus.TODO).size());
    return storyRepository.saveAndFlush(story);
  }

  /** Changes the column and leaves the story at its end, unless it was already there. */
  @Transactional
  public Story updateStatus(Long storyId, StoryStatus newStatus) {
    Story story = get(storyId);
    return story.getStatus() == newStatus
        ? story
        : place(story, sprintFor(story, newStatus), newStatus, List::size);
  }

  /** Goes right after `afterId`, first when it is null, or last if that story left the column. */
  @Transactional
  public Story move(Long storyId, StoryStatus status, Long afterId) {
    Story story = get(storyId);
    return place(
        story,
        sprintFor(story, status),
        status,
        column -> {
          if (afterId == null) return 0;
          int index = column.indexOf(afterId);
          return index < 0 ? column.size() : index + 1;
        });
  }

  /** Leaves the story at the end of a column of a sprint, or of the backlog. */
  @Transactional
  public Story place(Long storyId, Long sprintId, StoryStatus status) {
    Story story = get(storyId);
    Sprint sprint = sprintId == null ? null : sprint(story.getProject(), sprintId);
    boolean isStarted = sprint != null && status != null;
    return place(story, sprint, isStarted ? status : StoryStatus.TODO, List::size);
  }

  @Transactional(readOnly = true)
  public StoryDetailResponse detail(Long storyId) {
    Story story = get(storyId);
    Project project = story.getProject();
    return new StoryDetailResponse(
        StoryResponse.from(story),
        ProjectResponse.from(project),
        activeSprint(project).map(SprintResponse::from).orElse(null),
        memberRepository.findUsers(project.getWorkspace().getId()).stream()
            .map(UserResponse::from)
            .toList());
  }

  /** Rejects the edit when somebody else changed the story after it was read. */
  @Transactional
  public Story edit(Long storyId, StoryEditRequest request) {
    Story story = get(storyId);
    if (story.getVersion() != request.version()) {
      throw new ObjectOptimisticLockingFailureException(Story.class, storyId);
    }
    AppUser assignee =
        request.assigneeId() == null ? null : member(story.getProject(), request.assigneeId());
    story.edit(request.title().strip(), request.description(), assignee);
    return storyRepository.saveAndFlush(story);
  }

  @Transactional
  public void archive(Long storyId) {
    get(storyId).archive();
  }

  /** Back to the end of its column, or to the backlog if its sprint is over. */
  @Transactional
  public Story restore(Long storyId) {
    Story story =
        storyRepository
            .findAnyForMember(storyId, currentUser.username())
            .orElseThrow(() -> new NotFoundException("Story", storyId));
    if (story.getArchivedAt() == null) {
      return story;
    }
    story.restore();
    storyRepository.saveAndFlush(story);

    Sprint sprint = story.getSprint();
    return sprint != null && sprint.getStatus() == SprintStatus.ACTIVE
        ? place(story, sprint, story.getStatus(), List::size)
        : place(story, null, StoryStatus.TODO, List::size);
  }

  @Transactional
  public Story assign(Long storyId, Long assigneeId) {
    Story story = get(storyId);
    story.assignTo(assigneeId == null ? null : member(story.getProject(), assigneeId));
    return storyRepository.save(story);
  }

  private Story place(
      Story story, Sprint sprint, StoryStatus status, ToIntFunction<List<Long>> index) {
    projectRepository.lock(story.getProject().getId());

    List<Long> column = column(story, sprint, status);
    column.remove(story.getId());
    column.add(index.applyAsInt(column), story.getId());

    storyRepository.setPlace(story.getId(), sprint, status, OffsetDateTime.now());
    for (int position = 0; position < column.size(); position++) {
      storyRepository.setPosition(column.get(position), position);
    }

    // Those updates go straight to the database: read the story again.
    entityManager.refresh(story);
    return story;
  }

  /** Nothing in the backlog is started: starting a story brings it to the active sprint. */
  private Sprint sprintFor(Story story, StoryStatus status) {
    return story.getSprint() == null && status != StoryStatus.TODO
        ? activeSprint(story.getProject()).orElse(null)
        : story.getSprint();
  }

  private Optional<Sprint> activeSprint(Project project) {
    return sprintRepository.findByProjectIdAndStatus(project.getId(), SprintStatus.ACTIVE);
  }

  private List<Long> column(Story story, Sprint sprint, StoryStatus status) {
    return new ArrayList<>(
        storyRepository.findColumn(
            story.getProject().getId(), sprint == null ? null : sprint.getId(), status));
  }

  private AppUser member(Project project, Long userId) {
    return memberRepository
        .findMember(project.getWorkspace().getId(), userId)
        .orElseThrow(() -> new NotFoundException("User", userId));
  }

  private Sprint sprint(Project project, Long sprintId) {
    return sprintRepository
        .findByIdAndProjectId(sprintId, project.getId())
        .orElseThrow(() -> new NotFoundException("Sprint", sprintId));
  }

  private Story get(Long id) {
    return storyRepository
        .findForMember(id, currentUser.username())
        .orElseThrow(() -> new NotFoundException("Story", id));
  }
}
