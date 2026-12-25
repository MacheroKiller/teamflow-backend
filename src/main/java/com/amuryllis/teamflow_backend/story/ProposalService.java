package com.amuryllis.teamflow_backend.story;

import com.amuryllis.teamflow_backend.auth.CurrentUser;
import com.amuryllis.teamflow_backend.change.Author;
import com.amuryllis.teamflow_backend.change.ChangeLog;
import com.amuryllis.teamflow_backend.change.ChangeRepository;
import com.amuryllis.teamflow_backend.change.enums.ChangeType;
import com.amuryllis.teamflow_backend.error.ConflictException;
import com.amuryllis.teamflow_backend.error.NotFoundException;
import com.amuryllis.teamflow_backend.project.ProjectRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What assistants propose is decided here, and only by people. */
@Service
public class ProposalService {

  private final StoryRepository storyRepository;
  private final ChangeRepository changeRepository;
  private final ProjectRepository projectRepository;
  private final ChangeLog changeLog;
  private final StoryWriter writer;
  private final StoryTransfer storyTransfer;
  private final CurrentUser currentUser;

  ProposalService(
      StoryRepository storyRepository,
      ChangeRepository changeRepository,
      ProjectRepository projectRepository,
      ChangeLog changeLog,
      StoryWriter writer,
      StoryTransfer storyTransfer,
      CurrentUser currentUser) {
    this.storyRepository = storyRepository;
    this.changeRepository = changeRepository;
    this.projectRepository = projectRepository;
    this.changeLog = changeLog;
    this.writer = writer;
    this.storyTransfer = storyTransfer;
    this.currentUser = currentUser;
  }

  /** Does nothing when somebody else has just accepted it. */
  @Transactional
  public Story accept(Long storyId) {
    currentUser.requirePerson();
    Story story = writer.getToChange(storyId);
    if (story.isProposal()) {
      accept(story, changeLog.author());
    }
    return story;
  }

  /** What is left of a request. Empty when it was all decided already. */
  @Transactional
  public List<Story> acceptBatch(UUID batchId) {
    currentUser.requirePerson();
    projectRepository.lock(projectOf(batchId));
    Author author = changeLog.author();
    List<Story> stories = storyRepository.findProposals(batchId);
    stories.forEach(story -> accept(story, author));
    return stories;
  }

  @Transactional
  public void discard(Long storyId) {
    currentUser.requirePerson();
    Story story = writer.getToChange(storyId);
    if (!story.isProposal()) {
      throw new ConflictException(
          "Somebody accepted story #%d first. It can be archived.".formatted(story.getRef()));
    }
    storyTransfer.discard(changeLog.author(), List.of(story));
  }

  private void accept(Story story, Author author) {
    story.accept();
    storyRepository.saveAndFlush(story);
    changeLog.record(author, story, ChangeType.ACCEPTED, List.of());
  }

  private Long projectOf(UUID batchId) {
    return changeRepository
        .findProjectOfBatch(batchId, currentUser.username())
        .orElseThrow(() -> new NotFoundException("Batch", batchId));
  }
}
