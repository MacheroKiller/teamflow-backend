package com.amuryllis.teamflow_backend.sprint;

import com.amuryllis.teamflow_backend.sprint.enums.SprintStatus;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SprintRepository extends JpaRepository<Sprint, Long> {
  Optional<Sprint> findByProjectIdAndStatus(Long projectId, SprintStatus status);

  Optional<Sprint> findByIdAndProjectId(Long id, Long projectId);
}
