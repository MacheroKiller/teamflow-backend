package com.amuryllis.teamflow_backend.project;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface ProjectRepository extends JpaRepository<Project, Long> {
  @Query(
      """
      select p from Project p
      join WorkspaceMember m on m.workspace = p.workspace
      where m.user.username = :username
        and (:workspaceId is null or p.workspace.id = :workspaceId)
      order by p.id
      """)
  Page<Project> findAllForMember(String username, Long workspaceId, Pageable pageable);

  /** Whoever changes the order of a project's stories waits here for the previous change. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select p.id from Project p where p.id = :id")
  Long lock(Long id);

  /** As `lock`, for every project of a workspace, always in the same order. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select p.id from Project p where p.workspace.id = :workspaceId order by p.id")
  List<Long> lockAll(Long workspaceId);

  /** As `lock`, for whoever has not read the sprint yet. Null when it does not exist. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query(
      """
      select p.id from Project p
      where p.id = (select s.project.id from Sprint s where s.id = :id)
      """)
  Long lockOfSprint(Long id);

  /** As `lock`, for whoever has not read the story yet. Null when it does not exist. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query(
      """
      select p.id from Project p
      where p.id = (select s.project.id from Story s where s.id = :id)
      """)
  Long lockOfStory(Long id);

  /** Empty both when it does not exist and when the user is not a member. */
  @Query(
      """
      select p from Project p
      join WorkspaceMember m on m.workspace = p.workspace
      where p.id = :id and m.user.username = :username
      """)
  Optional<Project> findForMember(Long id, String username);
}
