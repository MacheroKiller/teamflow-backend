package com.amuryllis.teamflow_backend.workspace;

import com.amuryllis.teamflow_backend.user.AppUser;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface WorkspaceMemberRepository extends JpaRepository<WorkspaceMember, Long> {

  @Query(
      """
      select m.user from WorkspaceMember m
      where m.workspace.id = :workspaceId and m.user.id = :userId
      """)
  Optional<AppUser> findMember(Long workspaceId, Long userId);

  @Query(
      """
      select m.user from WorkspaceMember m
      where m.workspace.id = :workspaceId
      order by m.user.id
      """)
  List<AppUser> findUsers(Long workspaceId);

  @Query(
      """
      select m from WorkspaceMember m join fetch m.user
      where m.workspace.id = :workspaceId and m.user.id = :userId
      """)
  Optional<WorkspaceMember> findOne(Long workspaceId, Long userId);

  /** The first ones to arrive first, so whoever created it is at the top. */
  @Query(
      value =
          """
          select m from WorkspaceMember m join fetch m.user
          where m.workspace.id = :workspaceId
          order by m.id
          """,
      countQuery = "select count(m) from WorkspaceMember m where m.workspace.id = :workspaceId")
  Page<WorkspaceMember> findPage(Long workspaceId, Pageable pageable);

  @Query(
      """
      select count(m) > 0 from WorkspaceMember m
      where m.workspace.id = :workspaceId and m.user.username = :username and m.role = OWNER
      """)
  boolean isOwner(Long workspaceId, String username);

  @Query(
      "select count(m) from WorkspaceMember m where m.workspace.id = :workspaceId and m.role = OWNER")
  long countOwners(Long workspaceId);

  @Query("select count(m) from WorkspaceMember m where m.user.username = :username and m.role = OWNER")
  long countOwned(String username);

  // What each owner of a workspace has in all of theirs. An owner without any is not there.

  @Query(
      """
      select count(x) from Project x
      join WorkspaceMember m on m.workspace = x.workspace and m.role = OWNER
      where m.user.id in (
        select o.user.id from WorkspaceMember o
        where o.workspace.id = :workspaceId and o.role = OWNER)
      group by m.user.id
      """)
  List<Long> countProjects(Long workspaceId);

  @Query(
      """
      select count(x) from Sprint x
      join WorkspaceMember m on m.workspace = x.project.workspace and m.role = OWNER
      where m.user.id in (
        select o.user.id from WorkspaceMember o
        where o.workspace.id = :workspaceId and o.role = OWNER)
      group by m.user.id
      """)
  List<Long> countSprints(Long workspaceId);

  @Query(
      """
      select count(x) from Story x
      join WorkspaceMember m on m.workspace = x.project.workspace and m.role = OWNER
      where m.user.id in (
        select o.user.id from WorkspaceMember o
        where o.workspace.id = :workspaceId and o.role = OWNER)
      group by m.user.id
      """)
  List<Long> countStories(Long workspaceId);

  @Query("select m.user.username from WorkspaceMember m where m.workspace.id = :workspaceId")
  Set<String> findUsernames(Long workspaceId);

  @Query(
      """
      select m.user.username from WorkspaceMember m
      join Project p on p.workspace = m.workspace
      where p.id = :projectId
      """)
  Set<String> findUsernamesOfProject(Long projectId);
}
