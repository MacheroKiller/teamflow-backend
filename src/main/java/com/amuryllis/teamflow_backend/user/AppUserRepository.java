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

  /** Only the confirmed ones, in lower case. */
  Optional<AppUser> findByEmail(String email);

  boolean existsByEmail(String email);

  /** Until the end of the transaction, nobody else confirms that email. */
  @Query(
      value = "select 1 from pg_advisory_xact_lock(hashtextextended(:email, 0))",
      nativeQuery = true)
  Integer lockEmail(String email);

  boolean existsByUsernameAndSessionVersion(String username, int sessionVersion);
}
