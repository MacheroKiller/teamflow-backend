package com.amuryllis.teamflow_backend.sprint;

import com.amuryllis.teamflow_backend.account.AccountLimits;
import com.amuryllis.teamflow_backend.auth.CurrentUser;
import com.amuryllis.teamflow_backend.change.Author;
import com.amuryllis.teamflow_backend.change.ChangeLog;
import com.amuryllis.teamflow_backend.change.FieldChange;
import com.amuryllis.teamflow_backend.change.enums.ChangeType;
import com.amuryllis.teamflow_backend.error.ConflictException;
import com.amuryllis.teamflow_backend.error.InvalidRequestException;
import com.amuryllis.teamflow_backend.error.NotFoundException;
import com.amuryllis.teamflow_backend.project.Project;
import com.amuryllis.teamflow_backend.project.ProjectRepository;
import com.amuryllis.teamflow_backend.project.ProjectService;
import com.amuryllis.teamflow_backend.project.dto.ProjectResponse;
import com.amuryllis.teamflow_backend.sprint.dto.FinishSprintRequest;
import com.amuryllis.teamflow_backend.sprint.dto.SprintReportResponse;
import com.amuryllis.teamflow_backend.sprint.dto.SprintReportResponse.ByAssignee;
import com.amuryllis.teamflow_backend.sprint.dto.SprintReportResponse.ReportStory;
import com.amuryllis.teamflow_backend.sprint.dto.SprintRequest;
import com.amuryllis.teamflow_backend.sprint.dto.SprintResponse;
import com.amuryllis.teamflow_backend.sprint.dto.SprintSummaryResponse;
import com.amuryllis.teamflow_backend.sprint.dto.StoryCounts;
import com.amuryllis.teamflow_backend.sprint.enums.PendingProposals;
import com.amuryllis.teamflow_backend.sprint.enums.SprintStatus;
import com.amuryllis.teamflow_backend.story.Story;
import com.amuryllis.teamflow_backend.story.StoryRepository;
import com.amuryllis.teamflow_backend.story.StoryTransfer;
import com.amuryllis.teamflow_backend.story.enums.StoryStatus;
import com.amuryllis.teamflow_backend.user.dto.UserResponse;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The sprints of a project and their way: planned, active and closed. Only a person changes them,
 * and each change waits for the previous one of the project, as the ones of the stories.
 */
@Service
public class SprintService {

  private final SprintRepository sprintRepository;
  private final StoryRepository storyRepository;
  private final ProjectRepository projectRepository;
  private final ProjectService projectService;
  private final StoryTransfer storyTransfer;
  private final ChangeLog changeLog;
  private final CurrentUser currentUser;
  private final AccountLimits limits;

  public SprintService(
      SprintRepository sprintRepository,
      StoryRepository storyRepository,
      ProjectRepository projectRepository,
      ProjectService projectService,
      StoryTransfer storyTransfer,
      ChangeLog changeLog,
      CurrentUser currentUser,
      AccountLimits limits) {
    this.sprintRepository = sprintRepository;
    this.storyRepository = storyRepository;
    this.projectRepository = projectRepository;
    this.projectService = projectService;
    this.storyTransfer = storyTransfer;
    this.changeLog = changeLog;
    this.currentUser = currentUser;
    this.limits = limits;
  }

  @Transactional(readOnly = true)
  public Page<SprintSummaryResponse> list(Long projectId, Pageable pageable) {
    projectService.get(projectId);
    Page<Sprint> sprints = sprintRepository.findByProjectIdOrderByIdDesc(projectId, pageable);
    Map<Long, List<SprintCount>> counts =
        Stream.concat(
                sprintRepository.countStories(projectId).stream(),
                sprintRepository.countUnfinished(projectId).stream())
            .collect(Collectors.groupingBy(SprintCount::sprintId));
    return sprints.map(
        sprint ->
            SprintSummaryResponse.from(sprint, counts.getOrDefault(sprint.getId(), List.of())));
  }

  /** Planned: a person starts it later. */
  @Transactional
  public Sprint create(Long projectId, SprintRequest request) {
    currentUser.requirePerson();
    Project project = projectService.get(projectId);
    projectRepository.lock(projectId);
    limits.checkSprints(project.getWorkspace().getId());
    Sprint sprint = new Sprint(project, request.name().strip(), SprintStatus.PLANNED);
    edit(sprint, request);
    sprintRepository.save(sprint);
    record(sprint, ChangeType.SPRINT_CREATED, List.of());
    return sprint;
  }

  @Transactional
  public Sprint edit(Long sprintId, SprintRequest request) {
    Sprint sprint = getToChange(sprintId);
    if (sprint.isClosed()) {
      throw new ConflictException(
          "%s is finished, so it cannot change".formatted(sprint.getName()));
    }
    List<FieldChange> changes = edit(sprint, request);
    if (!changes.isEmpty()) {
      record(sprint, ChangeType.SPRINT_EDITED, changes);
    }
    return sprint;
  }

  @Transactional
  public Sprint start(Long sprintId) {
    Sprint sprint = getToChange(sprintId);
    if (sprint.getStatus() != SprintStatus.PLANNED) {
      throw new ConflictException("%s has already started".formatted(sprint.getName()));
    }
    sprintRepository
        .findByProjectIdAndStatus(sprint.getProject().getId(), SprintStatus.ACTIVE)
        .ifPresent(
            active -> {
              throw new ConflictException(
                  "Finish %s first. A project has one active sprint.".formatted(active.getName()));
            });
    sprint.start();
    record(sprint, ChangeType.SPRINT_STARTED, List.of());
    return sprint;
  }

  /** What is done stays in it for good. The rest goes on in another sprint or in the backlog. */
  @Transactional
  public Sprint finish(Long sprintId, FinishSprintRequest request) {
    Sprint sprint = getToChange(sprintId);
    if (!sprint.isActive()) {
      throw new ConflictException("%s is not active".formatted(sprint.getName()));
    }
    Sprint next = request.moveTo() == null ? null : planned(sprint, request.moveTo());
    List<Story> stories = storyRepository.findBoard(sprintId);
    List<Story> proposals = stories.stream().filter(Story::isProposal).toList();
    if (!proposals.isEmpty() && request.proposals() == null) {
      throw new ConflictException(
          "%s has proposals that wait for a person: %d. Say what to do with them."
              .formatted(sprint.getName(), proposals.size()));
    }
    List<Story> unfinished =
        stories.stream()
            .filter(story -> !story.isProposal() && story.getStatus() != StoryStatus.DONE)
            // The enum goes from left to right on the board: the most advanced first.
            .sorted(Comparator.comparing(Story::getStatus).reversed())
            .toList();

    sprint.finish(unfinished);
    // Moving the stories writes straight to the database, which must have this first.
    sprintRepository.flush();
    Author author = changeLog.author();
    storyTransfer.move(author, unfinished, next);
    if (request.proposals() == PendingProposals.DISCARD) {
      storyTransfer.discard(author, proposals);
    } else {
      storyTransfer.move(author, proposals, next);
    }
    record(sprint, ChangeType.SPRINT_FINISHED, List.of());
    return sprint;
  }

  /** Its stories go back to the backlog. */
  @Transactional
  public void delete(Long sprintId) {
    Sprint sprint = getToChange(sprintId);
    if (sprint.getStatus() != SprintStatus.PLANNED) {
      throw new ConflictException(
          "%s has already started. Only a planned sprint can be deleted."
              .formatted(sprint.getName()));
    }
    storyTransfer.move(changeLog.author(), storyRepository.findBoard(sprintId), null);
    record(sprint, ChangeType.SPRINT_DELETED, List.of());
    sprintRepository.delete(sprint);
  }

  @Transactional(readOnly = true)
  public SprintReportResponse report(Long sprintId) {
    Sprint sprint = get(sprintId);
    List<ReportLine> stories =
        Stream.concat(
                sprintRepository.findStories(sprintId).stream(),
                sprintRepository.findUnfinished(sprintId).stream())
            .toList();

    return new SprintReportResponse(
        SprintResponse.from(sprint),
        ProjectResponse.from(sprint.getProject()),
        StoryCounts.of(stories),
        byAssignee(stories),
        stories.stream()
            .filter(story -> story.status() == StoryStatus.DONE)
            .map(ReportStory::from)
            .toList(),
        stories.stream()
            .filter(story -> story.status() != StoryStatus.DONE)
            .sorted(Comparator.comparing(ReportLine::status).reversed())
            .map(ReportStory::from)
            .toList());
  }

  private Sprint get(Long sprintId) {
    return sprintRepository
        .findForMember(sprintId, currentUser.username())
        .orElseThrow(() -> new NotFoundException("Sprint", sprintId));
  }

  /** The sprint as the previous change left it: it is read once the project is locked. */
  private Sprint getToChange(Long sprintId) {
    currentUser.requirePerson();
    projectRepository.lockOfSprint(sprintId);
    return get(sprintId);
  }

  private Sprint planned(Sprint from, Long sprintId) {
    Sprint sprint =
        sprintRepository
            .findByIdAndProjectId(sprintId, from.getProject().getId())
            .orElseThrow(() -> new NotFoundException("Sprint", sprintId));
    if (sprint.getStatus() != SprintStatus.PLANNED) {
      throw new ConflictException(
          "%s is not planned. Choose another sprint or the backlog.".formatted(sprint.getName()));
    }
    return sprint;
  }

  private static List<FieldChange> edit(Sprint sprint, SprintRequest request) {
    if (request.startsOn() != null
        && request.endsOn() != null
        && request.endsOn().isBefore(request.startsOn())) {
      throw new InvalidRequestException("endsOn", "must not be before startsOn");
    }
    String name = request.name().strip();
    String goal =
        request.goal() == null || request.goal().isBlank() ? null : request.goal().strip();
    List<FieldChange> changes =
        Stream.of(
                FieldChange.of(FieldChange.NAME, sprint.getName(), name),
                FieldChange.of(FieldChange.GOAL, sprint.getGoal(), goal),
                FieldChange.of(FieldChange.STARTS_ON, sprint.getStartsOn(), request.startsOn()),
                FieldChange.of(FieldChange.ENDS_ON, sprint.getEndsOn(), request.endsOn()))
            .filter(FieldChange::differs)
            .toList();
    sprint.edit(name, goal, request.startsOn(), request.endsOn());
    return changes;
  }

  private void record(Sprint sprint, ChangeType type, List<FieldChange> fields) {
    changeLog.record(
        changeLog.author(), sprint.getProject().getId(), sprint.getName(), type, fields);
  }

  private static List<ByAssignee> byAssignee(List<ReportLine> stories) {
    return stories.stream()
        .collect(
            Collectors.groupingBy(
                story -> Optional.ofNullable(story.assignee()).map(UserResponse::from)))
        .entrySet()
        .stream()
        .map(group -> new ByAssignee(group.getKey().orElse(null), StoryCounts.of(group.getValue())))
        .sorted(
            Comparator.comparing(
                ByAssignee::assignee,
                Comparator.nullsLast(
                    Comparator.comparing(UserResponse::displayName, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(UserResponse::id))))
        .toList();
  }
}
