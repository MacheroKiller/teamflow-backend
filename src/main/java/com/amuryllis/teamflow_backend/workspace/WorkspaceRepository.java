package com.amuryllis.teamflow_backend.workspace;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface WorkspaceRepository extends JpaRepository<Workspace, Long> {

  @Query(
      """
      select m.workspace from WorkspaceMember m
      where m.user.username = :username
      order by m.workspace.id
      """)
  Page<Workspace> findAllForMember(String username, Pageable pageable);

  /** Empty both when it does not exist and when the user is not a member. */
  @Query(
      """
      select m.workspace from WorkspaceMember m
      where m.workspace.id = :id and m.user.username = :username
      """)
  Optional<Workspace> findForMember(Long id, String username);
}
