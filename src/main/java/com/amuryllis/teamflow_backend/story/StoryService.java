package com.amuryllis.teamflow_backend.story;

import com.amuryllis.teamflow_backend.account.AccountLimits;
import com.amuryllis.teamflow_backend.auth.CurrentUser;
import com.amuryllis.teamflow_backend.change.Author;
import com.amuryllis.teamflow_backend.change.ChangeLog;
import com.amuryllis.teamflow_backend.change.ChangeRepository;
import com.amuryllis.teamflow_backend.change.FieldChange;
import com.amuryllis.teamflow_backend.change.dto.ChangeResponse;
import com.amuryllis.teamflow_backend.change.enums.ChangeType;
import com.amuryllis.teamflow_backend.error.ConflictException;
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
import com.amuryllis.teamflow_backend.story.dto.StoryBatchRequest;
import com.amuryllis.teamflow_backend.story.dto.StoryBatchResponse;
import com.amuryllis.teamflow_backend.story.dto.StoryDetailResponse;
import com.amuryllis.teamflow_backend.story.dto.StoryEditRequest;
import com.amuryllis.teamflow_backend.story.dto.StoryQuery;
import com.amuryllis.teamflow_backend.story.dto.StoryRequest;
import com.amuryllis.teamflow_backend.story.dto.StoryResponse;
import com.amuryllis.teamflow_backend.story.enums.StoryStatus;
import com.amuryllis.teamflow_backend.user.AppUser;
import com.amuryllis.teamflow_backend.user.dto.UserResponse;
import com.amuryllis.teamflow_backend.workspace.WorkspaceMemberRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;
import java.util.stream.Stream;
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
  private final ChangeRepository changeRepository;
  private final ChangeLog changeLog;
  private final StoryWriter writer;
  private final AccountLimits limits;

  public StoryService(
      StoryRepository storyRepository,
      ProjectService projectService,
      ProjectRepository projectRepository,
      SprintRepository sprintRepository,
      WorkspaceMemberRepository memberRepository,
      CurrentUser currentUser,
      ChangeRepository changeRepository,
      ChangeLog changeLog,
      StoryWriter writer,
      AccountLimits limits) {
    this.storyRepository = storyRepository;
    this.projectService = projectService;
    this.projectRepository = projectRepository;
    this.sprintRepository = sprintRepository;
    this.memberRepository = memberRepository;
    this.currentUser = currentUser;
    this.changeRepository = changeRepository;
    this.changeLog = changeLog;
    this.writer = writer;
    this.limits = limits;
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

  /** What an assistant creates is always a proposal. */
  @Transactional
  public Story create(StoryRequest request) {
    var item =
        new StoryBatchRequest.Item(request.title(), request.description(), request.assigneeId());
    return create(changeLog.author(), request.projectId(), request.sprintId(), List.of(item))
        .getFirst();
  }

  /** All of them or none. */
  @Transactional
  public StoryBatchResponse createAll(StoryBatchRequest request) {
    Author author = changeLog.author().inBatch();
    return new StoryBatchResponse(
        author.batchId(),
        create(author, request.projectId(), request.sprintId(), request.stories()).stream()
            .map(StoryResponse::from)
            .toList());
  }

  private List<Story> create(
      Author author, Long projectId, Long sprintId, List<StoryBatchRequest.Item> items) {
    Project project = projectService.get(projectId);
    projectRepository.lock(projectId);
    limits.checkStories(project.getWorkspace().getId(), items.size());
    Sprint sprint = sprintId == null ? null : openSprint(project, sprintId);
    int position = writer.nextPosition(projectId, sprint);

    List<Story> created = new ArrayList<>();
    for (StoryBatchRequest.Item item : items) {
      Story story = new Story(project, item.title().strip(), item.description());
      if (item.assigneeId() != null) {
        story.assignTo(member(project, item.assigneeId()));
      }
      if (author.isAssistant()) {
        story.proposeBy(author.token(), author.batchId());
      }
      story.placeAt(sprint, position++);
      created.add(storyRepository.saveAndFlush(story));
      changeLog.record(
          author, story, author.isAssistant() ? ChangeType.PROPOSED : ChangeType.CREATED, List.of());
    }
    return created;
  }

  /** Changes the column and leaves the story at its end, unless it was already there. */
  @Transactional
  public Story updateStatus(Long storyId, StoryStatus newStatus) {
    Story story = writer.getAcceptedToChange(storyId);
    return story.getStatus() == newStatus
        ? story
        : place(story, sprintFor(story, newStatus), newStatus, List::size);
  }

  /** Goes right after `afterId`, first when it is null, or last if that story left the column. */
  @Transactional
  public Story move(Long storyId, StoryStatus status, Long afterId) {
    Story story = writer.getAcceptedToChange(storyId);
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
    Story story = writer.getAcceptedToChange(storyId);
    Sprint sprint = sprintId == null ? null : openSprint(story.getProject(), sprintId);
    if (sprint != null && !sprint.isActive()) {
      boolean isThere = story.getSprint() != null && story.getSprint().getId().equals(sprintId);
      return place(story, sprint, isThere ? story.getStatus() : StoryStatus.TODO, List::size);
    }
    return place(story, sprint, status == null ? StoryStatus.TODO : status, List::size);
  }

  @Transactional(readOnly = true)
  public StoryDetailResponse detail(Long storyId) {
    Story story = writer.get(storyId);
    Project project = story.getProject();
    List<Sprint> open = sprintRepository.findOpen(List.of(project.getId()));
    return new StoryDetailResponse(
        StoryResponse.from(story),
        ProjectResponse.from(project),
        open.stream().filter(Sprint::isActive).findFirst().map(SprintResponse::from).orElse(null),
        open.stream().map(SprintResponse::from).toList(),
        story.getSprint() == null ? null : SprintResponse.from(story.getSprint()),
        memberRepository.findUsers(project.getWorkspace().getId()).stream()
            .map(UserResponse::from)
            .toList());
  }

  /** Who changed what, the newest first. Also of an archived story. */
  @Transactional(readOnly = true)
  public Page<ChangeResponse> history(Long storyId, PageQuery page) {
    Story story =
        storyRepository
            .findAnyForMember(storyId, currentUser.username())
            .orElseThrow(() -> new NotFoundException("Story", storyId));
    return changeRepository.findHistory(story.getId(), page.pageable()).map(ChangeResponse::from);
  }

  /** Rejects the edit when somebody else changed the story after it was read. */
  @Transactional
  public Story edit(Long storyId, StoryEditRequest request) {
    Story story = writer.getToChange(storyId);
    if (story.getVersion() != request.version()) {
      throw new ObjectOptimisticLockingFailureException(Story.class, storyId);
    }
    AppUser assignee =
        request.assigneeId() == null ? null : member(story.getProject(), request.assigneeId());
    return edit(story, request.title().strip(), request.description(), assignee);
  }

  @Transactional
  public Story assign(Long storyId, Long assigneeId) {
    Story story = writer.getToChange(storyId);
    AppUser assignee = assigneeId == null ? null : member(story.getProject(), assigneeId);
    return edit(story, story.getTitle(), story.getDescription(), assignee);
  }

  @Transactional
  public void archive(Long storyId) {
    Story story = writer.getAcceptedToChange(storyId);
    story.archive();
    changeLog.record(changeLog.author(), story, ChangeType.ARCHIVED, List.of());
  }

  /** Back to the end of its column, or to the backlog if its sprint is over. */
  @Transactional
  public Story restore(Long storyId) {
    projectRepository.lockOfStory(storyId);
    Story story =
        storyRepository
            .findAnyForMember(storyId, currentUser.username())
            // A discarded proposal does not come back.
            .filter(found -> !found.isProposal())
            .orElseThrow(() -> new NotFoundException("Story", storyId));
    if (story.getArchivedAt() != null) {
      changeLog.record(
          changeLog.author(), story, ChangeType.RESTORED, writer.restore(story));
    }
    return story;
  }

  private Story edit(Story story, String title, String description, AppUser assignee) {
    AppUser previous = story.getAssignee();
    List<FieldChange> changes =
        Stream.of(
                FieldChange.of(FieldChange.TITLE, story.getTitle(), title),
                FieldChange.of(FieldChange.DESCRIPTION, story.getDescription(), description),
                FieldChange.named(
                    FieldChange.ASSIGNEE, id(previous), id(assignee), name(previous), name(assignee)))
            .filter(FieldChange::differs)
            .toList();
    if (changes.isEmpty()) {
      return story;
    }
    story.edit(title, description, assignee);
    storyRepository.saveAndFlush(story);
    changeLog.record(changeLog.author(), story, ChangeType.EDITED, changes);
    return story;
  }

  private Story place(
      Story story, Sprint sprint, StoryStatus status, ToIntFunction<List<Long>> index) {
    List<FieldChange> changes = writer.put(story, sprint, status, index);
    if (!changes.isEmpty()) {
      boolean isMoved =
          changes.stream()
              .anyMatch(
                  change ->
                      change.differs() && !change.field().equals(FieldChange.POSITION));
      changeLog.record(
          changeLog.author(),
          story,
          isMoved ? ChangeType.MOVED : ChangeType.REORDERED,
          changes);
    }
    return story;
  }

  /** Starting a story brings it to the active sprint, unless it already came started. */
  private Sprint sprintFor(Story story, StoryStatus status) {
    Sprint sprint = story.getSprint();
    if (status == StoryStatus.TODO
        || status == story.getStatus()
        || (sprint != null && sprint.isActive())) {
      return sprint;
    }
    return sprintRepository
        .findByProjectIdAndStatus(story.getProject().getId(), SprintStatus.ACTIVE)
        .orElseThrow(
            () ->
                new ConflictException(
                    "The project has no active sprint. A person has to start one first."));
  }

  private AppUser member(Project project, Long userId) {
    return memberRepository
        .findMember(project.getWorkspace().getId(), userId)
        .orElseThrow(() -> new NotFoundException("User", userId));
  }

  private Sprint openSprint(Project project, Long sprintId) {
    Sprint sprint =
        sprintRepository
            .findByIdAndProjectId(sprintId, project.getId())
            .orElseThrow(() -> new NotFoundException("Sprint", sprintId));
    if (sprint.isClosed()) {
      throw new ConflictException(
          "%s is finished, so it cannot get stories".formatted(sprint.getName()));
    }
    return sprint;
  }

  private static Long id(AppUser user) {
    return user == null ? null : user.getId();
  }

  private static String name(AppUser user) {
    return user == null ? null : UserResponse.from(user).displayName();
  }
}
