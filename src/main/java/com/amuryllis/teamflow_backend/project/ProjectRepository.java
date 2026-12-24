package com.amuryllis.teamflow_backend.project;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface ProjectRepository extends JpaRepository<Project, Long> {
  List<Project> findByWorkspaceId(Long workspaceId);

  /** Empty both when it does not exist and when the user is not a member. */
  @Query(
      """
      select p from Project p
      join WorkspaceMember m on m.workspace = p.workspace
      where p.id = :id and m.user.username = :username
      """)
  Optional<Project> findForMember(Long id, String username);
}
