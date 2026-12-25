package com.amuryllis.teamflow_backend.sprint;

import com.amuryllis.teamflow_backend.project.Project;
import com.amuryllis.teamflow_backend.sprint.enums.SprintStatus;
import com.amuryllis.teamflow_backend.story.Story;
import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;

@Entity
@Table(name = "sprints")
@Getter
public class Sprint {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "project_id", nullable = false)
  private Project project;

  @Column(nullable = false, length = 120)
  private String name;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private SprintStatus status;

  @Column(name = "starts_on")
  private LocalDate startsOn;

  @Column(name = "ends_on")
  private LocalDate endsOn;

  /** Null when it has none. */
  @Column(length = 500)
  private String goal;

  @Column(name = "created_at", nullable = false)
  private OffsetDateTime createdAt;

  /** Null until it is closed. */
  @Column(name = "finished_at")
  private OffsetDateTime finishedAt;

  @ElementCollection
  @CollectionTable(
      name = "sprint_unfinished_stories",
      joinColumns = @JoinColumn(name = "sprint_id"))
  private List<UnfinishedStory> unfinished = new ArrayList<>();

  protected Sprint() {}

  public Sprint(Project project, String name, SprintStatus status) {
    this.project = project;
    this.name = name;
    this.status = status;
    this.createdAt = OffsetDateTime.now();
  }

  public boolean isActive() {
    return status == SprintStatus.ACTIVE;
  }

  /** It cannot change any more, nor can its stories. */
  public boolean isClosed() {
    return status == SprintStatus.CLOSED;
  }

  void edit(String name, String goal, LocalDate startsOn, LocalDate endsOn) {
    this.name = name;
    this.goal = goal;
    this.startsOn = startsOn;
    this.endsOn = endsOn;
  }

  void start() {
    this.status = SprintStatus.ACTIVE;
  }

  void finish(List<Story> unfinished) {
    unfinished.forEach(story -> this.unfinished.add(new UnfinishedStory(story)));
    this.status = SprintStatus.CLOSED;
    this.finishedAt = OffsetDateTime.now();
  }
}
