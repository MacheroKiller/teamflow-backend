package com.amuryllis.teamflow_backend.story;

import com.amuryllis.teamflow_backend.project.Project;
import com.amuryllis.teamflow_backend.sprint.Sprint;
import com.amuryllis.teamflow_backend.story.enums.StoryStatus;
import com.amuryllis.teamflow_backend.user.AppUser;
import jakarta.persistence.*;
import jakarta.persistence.Version;
import java.time.OffsetDateTime;
import lombok.Getter;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

// Only the changed columns are written: an edit must not undo a move made meanwhile.
@DynamicUpdate
@Entity
@Table(name = "stories")
@Getter
public class Story {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "project_id", nullable = false)
  private Project project;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "assignee_id")
  private AppUser assignee;

  /** Null while the story is in the backlog. */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "sprint_id")
  private Sprint sprint;

  /** The number people see, unique in its project. A database trigger assigns it. */
  @Generated(event = EventType.INSERT)
  @Column(nullable = false, insertable = false, updatable = false)
  private Integer ref;

  /** Order inside its column. StoryRepository changes it, without a new version. */
  @Column(nullable = false)
  private int position;

  @Version
  @Column(nullable = false)
  private long version;

  @Column(name = "archived_at")
  private OffsetDateTime archivedAt;

  @Column(nullable = false, length = 200)
  private String title;

  @Column(columnDefinition = "TEXT")
  private String description;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private StoryStatus status;

  @Column(name = "created_at", nullable = false)
  private OffsetDateTime createdAt;

  @Column(name = "updated_at", nullable = false)
  private OffsetDateTime updatedAt;

  protected Story() {}

  public Story(Project project, String title, String description) {
    this.project = project;
    this.title = title;
    this.description = description;
    this.status = StoryStatus.TODO;
    this.createdAt = OffsetDateTime.now();
    this.updatedAt = OffsetDateTime.now();
  }

  /** For a new story, before saving it. */
  public void placeAt(Sprint sprint, int position) {
    this.sprint = sprint;
    this.position = position;
  }

  public void edit(String title, String description, AppUser assignee) {
    this.title = title;
    this.description = description;
    assignTo(assignee);
  }

  /** It leaves every list, but its row stays. */
  public void archive() {
    this.archivedAt = OffsetDateTime.now();
    this.updatedAt = this.archivedAt;
  }

  public void restore() {
    this.archivedAt = null;
    this.updatedAt = OffsetDateTime.now();
  }

  public void assignTo(AppUser user) {
    this.assignee = user;
    this.updatedAt = OffsetDateTime.now();
  }
}
