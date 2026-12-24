package com.amuryllis.teamflow_backend.workspace;

import com.amuryllis.teamflow_backend.user.AppUser;
import java.util.Optional;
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
}
