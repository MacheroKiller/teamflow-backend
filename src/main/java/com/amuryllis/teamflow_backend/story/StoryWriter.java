package com.amuryllis.teamflow_backend.story;

import com.amuryllis.teamflow_backend.auth.CurrentUser;
import com.amuryllis.teamflow_backend.change.FieldChange;
import com.amuryllis.teamflow_backend.error.ConflictException;
import com.amuryllis.teamflow_backend.error.NotFoundException;
import com.amuryllis.teamflow_backend.project.ProjectRepository;
import com.amuryllis.teamflow_backend.sprint.Sprint;
import com.amuryllis.teamflow_backend.story.enums.StoryStatus;
import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.ToIntFunction;
import org.springframework.stereotype.Component;

/**
 * What every change of a story shares. They all lock the project first, so they happen one after
 * another: the order of a column never breaks, and the ids of the changes follow the order in which
 * they are saved.
 */
@Component
class StoryWriter {

  private static final String BACKLOG = "Backlog";

  private final StoryRepository storyRepository;
  private final ProjectRepository projectRepository;
  private final CurrentUser currentUser;
  private final EntityManager entityManager;

  StoryWriter(
      StoryRepository storyRepository,
      ProjectRepository projectRepository,
      CurrentUser currentUser,
      EntityManager entityManager) {
    this.storyRepository = storyRepository;
    this.projectRepository = projectRepository;
    this.currentUser = currentUser;
    this.entityManager = entityManager;
  }

  Story get(Long id) {
    return storyRepository
        .findForMember(id, currentUser.username())
        .orElseThrow(() -> new NotFoundException("Story", id));
  }

  /** The story as the previous change left it: it is read once the project is locked. */
  Story getToChange(Long id) {
    projectRepository.lockOfStory(id);
    Story story = get(id);
    if (isInClosedSprint(story)) {
      throw new ConflictException(
          "Story #%d belongs to %s, which is finished, so it cannot change."
              .formatted(story.getRef(), story.getSprint().getName()));
    }
    return story;
  }

  /** A proposal has no place on the board until a person accepts it. */
  Story getAcceptedToChange(Long id) {
    Story story = getToChange(id);
    if (story.isProposal()) {
      throw new ConflictException(
          "Story #%d is a proposal. A person has to accept it first.".formatted(story.getRef()));
    }
    return story;
  }

  static boolean isInClosedSprint(Story story) {
    return story.getSprint() != null && story.getSprint().isClosed();
  }

  /**
   * What changes when the story goes to that place. Empty when it was already there. In the backlog
   * every story is TODO.
   */
  List<FieldChange> put(
      Story story, Sprint sprint, StoryStatus column, ToIntFunction<List<Long>> index) {
    StoryStatus status = sprint == null ? StoryStatus.TODO : column;
    Sprint oldSprint = story.getSprint();
    StoryStatus oldStatus = story.getStatus();
    int oldPosition = column(story, oldSprint, oldStatus).indexOf(story.getId());

    List<Long> ids = column(story, sprint, status);
    ids.remove(story.getId());
    int position = index.applyAsInt(ids);
    if (status == oldStatus && sameId(sprint, oldSprint) && position == oldPosition) {
      return List.of();
    }
    ids.add(position, story.getId());

    storyRepository.setPlace(story.getId(), sprint, status, OffsetDateTime.now());
    for (int i = 0; i < ids.size(); i++) {
      storyRepository.setPosition(ids.get(i), i);
    }
    // Those updates go straight to the database: read the story again.
    entityManager.refresh(story);
    return changes(oldStatus, oldSprint, oldPosition, status, sprint, position);
  }

  /**
   * Several stories to the end of a planned sprint, where each one keeps its column for when it
   * starts, or of the backlog, where all of them are TODO again.
   */
  List<List<FieldChange>> append(List<Story> stories, Sprint sprint) {
    if (stories.isEmpty()) {
      return List.of();
    }
    Long projectId = stories.getFirst().getProject().getId();
    int position = nextPosition(projectId, sprint);
    List<List<FieldChange>> all = new ArrayList<>();
    for (Story story : stories) {
      StoryStatus status = sprint == null ? StoryStatus.TODO : story.getStatus();
      all.add(
          changes(
              story.getStatus(),
              story.getSprint(),
              story.getPosition(),
              status,
              sprint,
              position));
      storyRepository.setPlace(story.getId(), sprint, status, OffsetDateTime.now());
      storyRepository.setPosition(story.getId(), position++);
      entityManager.refresh(story);
    }
    return all;
  }

  private static List<FieldChange> changes(
      StoryStatus oldStatus,
      Sprint oldSprint,
      int oldPosition,
      StoryStatus status,
      Sprint sprint,
      int position) {
    return List.of(
        FieldChange.of(FieldChange.STATUS, oldStatus, status),
        FieldChange.named(
            FieldChange.SPRINT, id(oldSprint), id(sprint), name(oldSprint), name(sprint)),
        FieldChange.of(FieldChange.POSITION, oldPosition, position));
  }

  /** Back to the end of its column, or to the backlog if its sprint is over. */
  List<FieldChange> restore(Story story) {
    story.restore();
    storyRepository.saveAndFlush(story);

    Sprint sprint = isInClosedSprint(story) ? null : story.getSprint();
    return put(story, sprint, story.getStatus(), List::size);
  }

  /** Where a new story goes: the end of TODO on the board, and of the whole list anywhere else. */
  int nextPosition(Long projectId, Sprint sprint) {
    return storyRepository.findNextPosition(
        projectId, id(sprint), listed(sprint, StoryStatus.TODO));
  }

  /** The ids of a column in order. Without a sprint, the ones of the backlog. */
  private List<Long> column(Story story, Sprint sprint, StoryStatus status) {
    return new ArrayList<>(
        storyRepository.findColumn(
            story.getProject().getId(), id(sprint), listed(sprint, status)));
  }

  /** Null for every column: only the active sprint shows them apart. The rest is a single list. */
  private static StoryStatus listed(Sprint sprint, StoryStatus status) {
    return sprint != null && sprint.isActive() ? status : null;
  }

  private static boolean sameId(Sprint one, Sprint other) {
    return Objects.equals(id(one), id(other));
  }

  private static Long id(Sprint sprint) {
    return sprint == null ? null : sprint.getId();
  }

  private static String name(Sprint sprint) {
    return sprint == null ? BACKLOG : sprint.getName();
  }
}
