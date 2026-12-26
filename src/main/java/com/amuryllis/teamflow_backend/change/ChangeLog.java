package com.amuryllis.teamflow_backend.change;

import com.amuryllis.teamflow_backend.auth.CurrentUser;
import com.amuryllis.teamflow_backend.change.enums.ChangeType;
import com.amuryllis.teamflow_backend.error.NotFoundException;
import com.amuryllis.teamflow_backend.story.Story;
import com.amuryllis.teamflow_backend.token.PersonalAccessToken;
import com.amuryllis.teamflow_backend.token.TokenRepository;
import com.amuryllis.teamflow_backend.user.AppUser;
import com.amuryllis.teamflow_backend.user.AppUserRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes who changed what. Whoever changes a story, a sprint or a project calls it in the same
 * transaction.
 */
@Service
public class ChangeLog {

  private final ChangeRepository changeRepository;
  private final AppUserRepository userRepository;
  private final TokenRepository tokenRepository;
  private final CurrentUser currentUser;
  private final ApplicationEventPublisher events;

  public ChangeLog(
      ChangeRepository changeRepository,
      AppUserRepository userRepository,
      TokenRepository tokenRepository,
      CurrentUser currentUser,
      ApplicationEventPublisher events) {
    this.changeRepository = changeRepository;
    this.userRepository = userRepository;
    this.tokenRepository = tokenRepository;
    this.currentUser = currentUser;
    this.events = events;
  }

  /** Ask for it once per request: each call from a program starts another batch. */
  @Transactional(readOnly = true)
  public Author author() {
    String username = currentUser.username();
    AppUser user =
        userRepository
            .findByUsername(username)
            .orElseThrow(() -> new NotFoundException("User", username));
    PersonalAccessToken token =
        currentUser.tokenId().flatMap(tokenRepository::findById).orElse(null);
    return new Author(user, token, token == null ? null : UUID.randomUUID());
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void record(Author author, Story story, ChangeType type, List<FieldChange> fields) {
    save(new StoryChange(author, story, type, fields), story.getId());
  }

  /** What happens to a project or to one of its sprints, by its name. */
  @Transactional(propagation = Propagation.MANDATORY)
  public void record(
      Author author, Long projectId, String subject, ChangeType type, List<FieldChange> fields) {
    save(new StoryChange(author, projectId, subject, type, fields), null);
  }

  private void save(StoryChange change, Long storyId) {
    changeRepository.save(change);
    events.publishEvent(new StoryChanged(change.getProjectId(), change.getId(), storyId));
  }
}
