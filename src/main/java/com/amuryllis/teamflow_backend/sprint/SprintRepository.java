package com.amuryllis.teamflow_backend.sprint;

import com.amuryllis.teamflow_backend.sprint.enums.SprintStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface SprintRepository extends JpaRepository<Sprint, Long> {
  Optional<Sprint> findByProjectIdAndStatus(Long projectId, SprintStatus status);

  /** The ones where a story can go: the active one first, and then the planned ones by date. */
  @Query(
      """
      select s from Sprint s
      where s.project.id in :projectIds and s.status <> CLOSED
      order by case when s.status = ACTIVE then 0 else 1 end, s.startsOn nulls last, s.id
      """)
  List<Sprint> findOpen(Collection<Long> projectIds);

  Optional<Sprint> findByIdAndProjectId(Long id, Long projectId);

  Page<Sprint> findByProjectIdOrderByIdDesc(Long projectId, Pageable pageable);

  /** The archived stories do not count. */
  @Query(
      """
      select new com.amuryllis.teamflow_backend.sprint.SprintCount(
        s.sprint.id, s.status, count(s), count(s.proposedBy.id))
      from Story s
      where s.project.id = :projectId and s.sprint is not null and s.archivedAt is null
      group by s.sprint.id, s.status
      """)
  List<SprintCount> countStories(Long projectId);

  @Query(
      """
      select new com.amuryllis.teamflow_backend.sprint.SprintCount(
        s.id, u.status, count(u.story.id), 0L)
      from Sprint s join s.unfinished u
      where s.project.id = :projectId
      group by s.id, u.status
      """)
  List<SprintCount> countUnfinished(Long projectId);

  /** The stories that a sprint has now. The proposals do not count. */
  @Query(
      """
      select new com.amuryllis.teamflow_backend.sprint.ReportLine(
        s.id, s.ref, s.title, s.status, a)
      from Story s left join s.assignee a
      where s.sprint.id = :sprintId and s.archivedAt is null and s.proposedBy is null
      order by s.position, s.id
      """)
  List<ReportLine> findStories(Long sprintId);

  /** What was left when it finished, as it was then. */
  @Query(
      """
      select new com.amuryllis.teamflow_backend.sprint.ReportLine(
        story.id, story.ref, story.title, u.status, a)
      from Sprint s join s.unfinished u join u.story story left join u.assignee a
      where s.id = :sprintId
      order by story.ref
      """)
  List<ReportLine> findUnfinished(Long sprintId);

  /** Empty both when it does not exist and when the user is not a member. */
  @Query(
      """
      select s from Sprint s
      join fetch s.project p
      join WorkspaceMember m on m.workspace = p.workspace
      where s.id = :id and m.user.username = :username
      """)
  Optional<Sprint> findForMember(Long id, String username);
}
