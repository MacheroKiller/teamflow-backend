package com.amuryllis.teamflow_backend.story;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface StoryRepository extends JpaRepository<Story, Long> {
  List<Story> findByProjectId(Long projectId);

  /** Empty both when it does not exist and when the user is not a member. */
  @Query(
      """
      select s from Story s
      join WorkspaceMember m on m.workspace = s.project.workspace
      where s.id = :id and m.user.username = :username
      """)
  Optional<Story> findForMember(Long id, String username);
}
