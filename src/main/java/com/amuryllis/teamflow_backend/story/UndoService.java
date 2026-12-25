package com.amuryllis.teamflow_backend.story;

import com.amuryllis.teamflow_backend.auth.CurrentUser;
import com.amuryllis.teamflow_backend.change.Author;
import com.amuryllis.teamflow_backend.change.ChangeLog;
import com.amuryllis.teamflow_backend.change.ChangeRepository;
import com.amuryllis.teamflow_backend.change.FieldChange;
import com.amuryllis.teamflow_backend.change.StoryChange;
import com.amuryllis.teamflow_backend.change.dto.UndoResponse;
import com.amuryllis.teamflow_backend.change.dto.UndoResponse.KeptStory;
import com.amuryllis.teamflow_backend.change.enums.ChangeType;
import com.amuryllis.teamflow_backend.error.ConflictException;
import com.amuryllis.teamflow_backend.error.NotFoundException;
import com.amuryllis.teamflow_backend.project.ProjectRepository;
import com.amuryllis.teamflow_backend.sprint.Sprint;
import com.amuryllis.teamflow_backend.sprint.SprintRepository;
import com.amuryllis.teamflow_backend.story.enums.StoryStatus;
import com.amuryllis.teamflow_backend.user.AppUser;
import com.amuryllis.teamflow_backend.workspace.WorkspaceMemberRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Takes back everything that one request of a program did. What somebody changed afterwards stays:
 * a value that was changed again is not touched, nor a new story that somebody has worked on.
 */
@Service
public class UndoService {

  private final StoryRepository storyRepository;
  private final ChangeRepository changeRepository;
  private final ProjectRepository projectRepository;
  private final SprintRepository sprintRepository;
  private final WorkspaceMemberRepository memberRepository;
  private final ChangeLog changeLog;
  private final StoryWriter writer;
  private final CurrentUser currentUser;

  UndoService(
      StoryRepository storyRepository,
      ChangeRepository changeRepository,
      ProjectRepository projectRepository,
      SprintRepository sprintRepository,
      WorkspaceMemberRepository memberRepository,
      ChangeLog changeLog,
      StoryWriter writer,
      CurrentUser currentUser) {
    this.storyRepository = storyRepository;
    this.changeRepository = changeRepository;
    this.projectRepository = projectRepository;
    this.sprintRepository = sprintRepository;
    this.memberRepository = memberRepository;
    this.changeLog = changeLog;
    this.writer = writer;
    this.currentUser = currentUser;
  }

  @Transactional
  public UndoResponse undo(UUID batchId) {
    currentUser.requirePerson();
    Long projectId =
        changeRepository
            .findProjectOfBatch(batchId, currentUser.username())
            .orElseThrow(() -> new NotFoundException("Batch", batchId));
    projectRepository.lock(projectId);
    List<StoryChange> batch = changeRepository.findBatch(batchId);
    if (batch.isEmpty()) {
      throw new ConflictException("This request was already undone");
    }

    Author author = changeLog.author();
    int undone = 0;
    List<KeptStory> kept = new ArrayList<>();
    for (StoryChange change : batch) {
      Story story = change.getStory();
      List<StoryChange> later = later(change, story);
      boolean wasThere = story.getArchivedAt() == null;
      boolean isClosed = wasThere && StoryWriter.isInClosedSprint(story);

      List<FieldChange> reverted = isClosed ? null : revert(change, story, later);
      if (reverted != null) {
        changeLog.record(author, story, ChangeType.UNDONE, reverted);
        undone++;
      }
      change.markUndone();
      // A story that somebody had already taken away has nothing to tell.
      if ((isClosed || !later.isEmpty()) && wasThere) {
        kept.add(KeptStory.from(story, later));
      }
    }
    return new UndoResponse(undone, kept.reversed());
  }

  /**
   * What others did to the story after a change. A proposal that only changed place still waits as
   * it was: it moves by itself when its sprint finishes.
   */
  private List<StoryChange> later(StoryChange change, Story story) {
    return changeRepository
        .findLater(story.getId(), change.getId(), change.getBatchId())
        .stream()
        .filter(other -> !story.isProposal() || other.getType() != ChangeType.MOVED)
        .toList();
  }

  /** What went back, or null when nothing did. */
  private List<FieldChange> revert(StoryChange change, Story story, List<StoryChange> later) {
    boolean isArchived = story.getArchivedAt() != null;
    return switch (change.getType()) {
      case CREATED, PROPOSED, RESTORED -> {
        if (isArchived || !later.isEmpty()) yield null;
        story.archive();
        yield List.of();
      }
      case ARCHIVED -> isArchived ? writer.restore(story) : null;
      case EDITED, MOVED, REORDERED -> isArchived ? null : revertFields(change, story, later);
      // A decision of a person, which a request never has.
      default -> null;
    };
  }

  private List<FieldChange> revertFields(
      StoryChange change, Story story, List<StoryChange> later) {
    var changedAgain =
        later.stream()
            .flatMap(other -> other.getFields().stream())
            .filter(FieldChange::differs)
            .map(FieldChange::field)
            .collect(Collectors.toSet());
    boolean isMovedAgain = changedAgain.stream().anyMatch(FieldChange::isPlace);
    Predicate<FieldChange> isStanding =
        field ->
            FieldChange.isPlace(field.field())
                ? !isMovedAgain
                : !changedAgain.contains(field.field());
    List<FieldChange> back =
        change.getFields().stream().filter(isStanding).map(FieldChange::reversed).toList();
    if (back.isEmpty()) {
      return null;
    }

    String title = story.getTitle();
    String description = story.getDescription();
    AppUser assignee = story.getAssignee();
    StoryStatus status = null;
    Sprint sprint = null;
    int position = 0;
    for (FieldChange field : back) {
      switch (field.field()) {
        case FieldChange.TITLE -> title = field.to();
        case FieldChange.DESCRIPTION -> description = field.to();
        case FieldChange.ASSIGNEE -> assignee = member(story, field.to());
        case FieldChange.STATUS -> status = StoryStatus.valueOf(field.to());
        case FieldChange.SPRINT -> sprint = sprint(story, field.to());
        case FieldChange.POSITION -> position = Integer.parseInt(field.to());
        default -> throw new IllegalStateException("Unknown field " + field.field());
      }
    }
    if (status != null) {
      int index = position;
      writer.put(story, sprint, status, column -> Math.min(index, column.size()));
    } else {
      story.edit(title, description, assignee);
      storyRepository.saveAndFlush(story);
    }
    return back;
  }

  /** Null, which is the backlog, when that sprint is over. */
  private Sprint sprint(Story story, String id) {
    return id == null
        ? null
        : sprintRepository
            .findByIdAndProjectId(Long.valueOf(id), story.getProject().getId())
            .filter(sprint -> !sprint.isClosed())
            .orElse(null);
  }

  /** Null when that person left the workspace. */
  private AppUser member(Story story, String id) {
    return id == null
        ? null
        : memberRepository
            .findMember(story.getProject().getWorkspace().getId(), Long.valueOf(id))
            .orElse(null);
  }
}
