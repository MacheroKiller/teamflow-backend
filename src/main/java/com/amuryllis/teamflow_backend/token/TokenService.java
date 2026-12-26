package com.amuryllis.teamflow_backend.token;

import com.amuryllis.teamflow_backend.auth.ApiAuthentication;
import com.amuryllis.teamflow_backend.auth.CurrentUser;
import com.amuryllis.teamflow_backend.error.ConflictException;
import com.amuryllis.teamflow_backend.error.NotFoundException;
import com.amuryllis.teamflow_backend.token.dto.NewTokenResponse;
import com.amuryllis.teamflow_backend.token.dto.TokenRequest;
import com.amuryllis.teamflow_backend.token.dto.TokenResponse;
import com.amuryllis.teamflow_backend.user.AppUser;
import com.amuryllis.teamflow_backend.user.AppUserRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TokenService {

  /** Lets people and secret scanners recognise one at a glance. */
  private static final String PREFIX = "tf_pat_";

  private static final int RANDOM_BYTES = 32;
  private static final int MAX_PER_USER = 20;
  // Writing it on every request would cost more than the request.
  private static final Duration LAST_USED_PRECISION = Duration.ofMinutes(1);

  private final SecureRandom random = new SecureRandom();
  private final TokenRepository tokenRepository;
  private final AppUserRepository appUserRepository;
  private final CurrentUser currentUser;

  public TokenService(
      TokenRepository tokenRepository,
      AppUserRepository appUserRepository,
      CurrentUser currentUser) {
    this.tokenRepository = tokenRepository;
    this.appUserRepository = appUserRepository;
    this.currentUser = currentUser;
  }

  public static boolean isPersonalToken(String token) {
    return token.startsWith(PREFIX);
  }

  /** Reads the database every time, so a revoked token stops working at once. */
  @Transactional
  public Optional<ApiAuthentication> authenticate(String token) {
    OffsetDateTime now = OffsetDateTime.now();
    Optional<PersonalAccessToken> found = tokenRepository.findUsable(hash(token), now);
    found
        .filter(
            usable ->
                usable.getLastUsedAt() == null
                    || usable.getLastUsedAt().isBefore(now.minus(LAST_USED_PRECISION)))
        .ifPresent(usable -> tokenRepository.setLastUsed(usable.getId(), now));
    return found.map(
        usable ->
            ApiAuthentication.personalToken(
                usable.getUser().getUsername(),
                usable.getId(),
                usable.getScope(),
                usable.getKind()));
  }

  @Transactional(readOnly = true)
  public Page<PersonalAccessToken> list(Pageable pageable) {
    return tokenRepository.findOwn(currentUser.username(), pageable);
  }

  @Transactional
  public NewTokenResponse create(TokenRequest request) {
    AppUser owner =
        appUserRepository
            .findByUsername(currentUser.username())
            .orElseThrow(() -> new NotFoundException("User", currentUser.username()));
    if (tokenRepository.countOwn(owner.getUsername()) >= MAX_PER_USER) {
      throw new ConflictException(
          "There can be %d tokens at most. Revoke one first.".formatted(MAX_PER_USER));
    }

    byte[] bytes = new byte[RANDOM_BYTES];
    random.nextBytes(bytes);
    String token = PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

    PersonalAccessToken saved =
        tokenRepository.save(
            new PersonalAccessToken(
                owner,
                request.name().strip(),
                hash(token),
                token.substring(token.length() - 4),
                request.scope(),
                request.kind(),
                request.expiresInDays()));
    return new NewTokenResponse(token, TokenResponse.from(saved));
  }

  @Transactional
  public void revoke(Long id) {
    tokenRepository
        .findOwn(id, currentUser.username())
        .orElseThrow(() -> new NotFoundException("Token", id))
        .revoke();
  }

  @Transactional
  public void revokeAll(String username) {
    tokenRepository.revokeOwn(username, OffsetDateTime.now());
  }

  /** A plain hash is enough: unlike a password, 256 random bits cannot be guessed. */
  private static String hash(String token) {
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
