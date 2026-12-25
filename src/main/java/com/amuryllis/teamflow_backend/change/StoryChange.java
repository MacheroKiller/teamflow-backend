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

/** One line of the history of a story. Only `undoneAt` changes after it is written. */
@Entity
@Table(name = "story_changes")
@Getter
public class StoryChange {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "project_id", nullable = false)
  private Long projectId;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "story_id", nullable = false)
  private Story story;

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
    this.projectId = story.getProject().getId();
    this.story = story;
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
