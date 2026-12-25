package com.amuryllis.teamflow_backend.change;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface ChangeRepository extends JpaRepository<StoryChange, Long> {

  @Query("select coalesce(max(c.id), 0) from StoryChange c where c.projectId = :projectId")
  long findLastId(Long projectId);

  /** The newest first. */
  @Query(
      value =
          """
          select c from StoryChange c join fetch c.author left join fetch c.token
          where c.story.id = :storyId and c.type <> REORDERED
          order by c.id desc
          """,
      countQuery =
          """
          select count(c) from StoryChange c
          where c.story.id = :storyId and c.type <> REORDERED
          """)
  Page<StoryChange> findHistory(Long storyId, Pageable pageable);

  /** What happened to the project itself and to its sprints, the newest first. */
  @Query(
      value =
          """
          select c from StoryChange c join fetch c.author left join fetch c.token
          where c.projectId = :projectId and c.story is null
          order by c.id desc
          """,
      countQuery =
          """
          select count(c) from StoryChange c
          where c.projectId = :projectId and c.story is null
          """)
  Page<StoryChange> findProjectHistory(Long projectId, Pageable pageable);

  /** Empty both when it does not exist and when the user is not a member. */
  @Query(
      """
      select distinct c.projectId from StoryChange c
      join WorkspaceMember m on m.workspace = c.story.project.workspace
      where c.batchId = :batchId and m.user.username = :username
      """)
  Optional<Long> findProjectOfBatch(UUID batchId, String username);

  /** What is left to undo, the last first. */
  @Query(
      """
      select c from StoryChange c join fetch c.story
      where c.batchId = :batchId and c.undoneAt is null
      order by c.id desc
      """)
  List<StoryChange> findBatch(UUID batchId);

  /** What others did to a story after a change of a batch, and still stands. */
  @Query(
      """
      select c from StoryChange c join fetch c.author left join fetch c.token
      where c.story.id = :storyId and c.id > :changeId and c.undoneAt is null
        and c.type not in (ACCEPTED, UNDONE)
        and (c.batchId is null or c.batchId <> :batchId)
      order by c.id
      """)
  List<StoryChange> findLater(Long storyId, Long changeId, UUID batchId);
}
