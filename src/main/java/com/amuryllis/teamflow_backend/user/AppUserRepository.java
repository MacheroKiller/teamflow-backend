package com.amuryllis.teamflow_backend.user;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface AppUserRepository extends JpaRepository<AppUser, Long> {
  Optional<AppUser> findByUsername(String username);

  /** As people write it, whatever its capitals. The rest of the app uses the exact name. */
  @Query("select u from AppUser u where lower(u.username) = lower(:username)")
  Optional<AppUser> findInAnyCase(String username);

  boolean existsByUsernameAndSessionVersion(String username, int sessionVersion);
}
