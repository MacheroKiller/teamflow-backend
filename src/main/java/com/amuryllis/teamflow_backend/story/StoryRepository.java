package com.amuryllis.teamflow_backend.story;

import com.amuryllis.teamflow_backend.sprint.Sprint;
import com.amuryllis.teamflow_backend.story.enums.StoryStatus;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface StoryRepository
    extends JpaRepository<Story, Long>, JpaSpecificationExecutor<Story> {

  @Query(
      """
      select s from Story s
      where s.sprint.id = :sprintId and s.archivedAt is null
      order by s.position, s.id
      """)
  List<Story> findBoard(Long sprintId);

  @Query(
      """
      select s from Story s
      where s.project.id = :projectId and s.sprint is null and s.archivedAt is null
      order by s.position, s.id
      """)
  List<Story> findBacklog(Long projectId);

  /** The ids of a column in order, or of every column. Without a sprint, of the backlog. */
  @Query(
      """
      select s.id from Story s
      where s.project.id = :projectId and (:status is null or s.status = :status)
        and s.archivedAt is null
        and (s.sprint.id = :sprintId or (:sprintId is null and s.sprint is null))
      order by s.position, s.id
      """)
  List<Long> findColumn(Long projectId, Long sprintId, StoryStatus status);

  /**
   * After the last one of a column, or of all of them. The positions can have gaps, so counting is
   * not enough.
   */
  @Query(
      """
      select coalesce(max(s.position), -1) + 1 from Story s
      where s.project.id = :projectId and (:status is null or s.status = :status)
        and s.archivedAt is null
        and (s.sprint.id = :sprintId or (:sprintId is null and s.sprint is null))
      """)
  int findNextPosition(Long projectId, Long sprintId, StoryStatus status);

  @Modifying
  @Query("update Story s set s.position = :position where s.id = :id and s.position <> :position")
  void setPosition(Long id, int position);

  @Modifying
  @Query(
      """
      update Story s set s.sprint = :sprint, s.status = :status, s.updatedAt = :now
      where s.id = :id
      """)
  void setPlace(Long id, Sprint sprint, StoryStatus status, OffsetDateTime now);

  /** Also the archived ones, which can come back. Not the ones of a finished sprint. */
  @Query(
      """
      select s from Story s left join s.sprint sprint
      where s.project.workspace.id = :workspaceId and s.assignee.id = :userId
        and (sprint is null or sprint.status <> CLOSED)
      order by s.id
      """)
  List<Story> findAssigned(Long workspaceId, Long userId);

  /** What is left to accept of what an assistant proposed in one request. */
  @Query(
      """
      select s from Story s
      where s.proposedBatchId = :batchId and s.archivedAt is null
      order by s.position, s.id
      """)
  List<Story> findProposals(UUID batchId);

  /** Also the archived ones. */
  @Query(
      """
      select s from Story s
      join WorkspaceMember m on m.workspace = s.project.workspace
      where s.id = :id and m.user.username = :username
      """)
  Optional<Story> findAnyForMember(Long id, String username);

  /** Empty when it does not exist, when it is archived and when the user is not a member. */
  @Query(
      """
      select s from Story s
      join WorkspaceMember m on m.workspace = s.project.workspace
      where s.id = :id and s.archivedAt is null and m.user.username = :username
      """)
  Optional<Story> findForMember(Long id, String username);
}
