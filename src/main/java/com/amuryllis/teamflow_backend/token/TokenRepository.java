package com.amuryllis.teamflow_backend.token;

import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface TokenRepository extends JpaRepository<PersonalAccessToken, Long> {

  @Query(
      """
      select t from PersonalAccessToken t join fetch t.user
      where t.tokenHash = :hash and t.revokedAt is null and t.expiresAt > :now
      """)
  Optional<PersonalAccessToken> findUsable(String hash, OffsetDateTime now);

  /** Also the expired ones, until their owner removes them. */
  @Query(
      """
      select t from PersonalAccessToken t
      where t.user.username = :username and t.revokedAt is null
      order by t.id desc
      """)
  Page<PersonalAccessToken> findOwn(String username, Pageable pageable);

  @Query(
      """
      select t from PersonalAccessToken t
      where t.id = :id and t.user.username = :username and t.revokedAt is null
      """)
  Optional<PersonalAccessToken> findOwn(Long id, String username);

  @Query(
      """
      select count(t) from PersonalAccessToken t
      where t.user.username = :username and t.revokedAt is null
      """)
  long countOwn(String username);

  @Modifying
  @Query(
      """
      update PersonalAccessToken t set t.revokedAt = :now
      where t.revokedAt is null
        and t.user.id = (select u.id from AppUser u where u.username = :username)
      """)
  void revokeOwn(String username, OffsetDateTime now);

  @Modifying
  @Query("update PersonalAccessToken t set t.lastUsedAt = :now where t.id = :id")
  void setLastUsed(Long id, OffsetDateTime now);
}
