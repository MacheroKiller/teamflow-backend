package com.amuryllis.teamflow_backend.change;

import com.amuryllis.teamflow_backend.change.enums.ChangeType;
import com.amuryllis.teamflow_backend.story.Story;
import com.amuryllis.teamflow_backend.token.PersonalAccessToken;
import com.amuryllis.teamflow_backend.user.AppUser;
import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * One line of the history of a story, or of its project and its sprints. Only `undoneAt` changes
 * after it is written.
 */
@Entity
@Table(name = "story_changes")
@Getter
public class StoryChange {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "project_id", nullable = false)
  private Long projectId;

  /** Null when what changed is the project or a sprint. */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "story_id")
  private Story story;

  /** The name of the project or of the sprint that changed. Null when it is a story. */
  @Column(length = 120)
  private String subject;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "author_id", nullable = false)
  private AppUser author;

  /** Null when the author did it from the web. */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "token_id")
  private PersonalAccessToken token;

  @Column(name = "batch_id")
  private UUID batchId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private ChangeType type;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(nullable = false)
  private List<FieldChange> fields;

  @Column(name = "created_at", nullable = false)
  private OffsetDateTime createdAt;

  @Column(name = "undone_at")
  private OffsetDateTime undoneAt;

  protected StoryChange() {}

  StoryChange(Author author, Story story, ChangeType type, List<FieldChange> fields) {
    this(author, story.getProject().getId(), type, fields);
    this.story = story;
  }

  StoryChange(
      Author author, Long projectId, String subject, ChangeType type, List<FieldChange> fields) {
    this(author, projectId, type, fields);
    this.subject = subject;
  }

  private StoryChange(Author author, Long projectId, ChangeType type, List<FieldChange> fields) {
    this.projectId = projectId;
    this.author = author.user();
    this.token = author.token();
    this.batchId = author.batchId();
    this.type = type;
    this.fields = List.copyOf(fields);
    this.createdAt = OffsetDateTime.now();
  }

  public void markUndone() {
    this.undoneAt = OffsetDateTime.now();
  }
}
