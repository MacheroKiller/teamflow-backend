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

  List<Sprint> findByProjectIdInAndStatus(Collection<Long> projectIds, SprintStatus status);

  Optional<Sprint> findByIdAndProjectId(Long id, Long projectId);

  Page<Sprint> findByProjectIdOrderByIdDesc(Long projectId, Pageable pageable);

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
