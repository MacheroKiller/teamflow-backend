package com.amuryllis.teamflow_backend.auth;

import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.Optional;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

  private static final String PUBLIC_SECRET_PREFIX = "dev-only-";

  private final SecretKey key;
  private final long expirationMinutes;

  public JwtService(
      @Value("${app.jwt.secret}") String secret,
      @Value("${app.jwt.expiration-minutes}") long expirationMinutes,
      Environment environment) {
    requirePrivateSecret(secret, environment);
    this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    this.expirationMinutes = expirationMinutes;
  }

  /** Whoever knows the secret can sign a token for any user, and the development one is public. */
  private static void requirePrivateSecret(String secret, Environment environment) {
    if (environment.acceptsProfiles(Profiles.of("dev"))) {
      return;
    }
    if (secret.isBlank() || secret.strip().startsWith(PUBLIC_SECRET_PREFIX)) {
      throw new IllegalStateException(
          "Set JWT_SECRET to a private value of at least 32 characters. To work locally, start with"
              + " SPRING_PROFILES_ACTIVE=dev.");
    }
  }

  public String generateToken(String username) {
    Instant now = Instant.now();
    return Jwts.builder()
        .subject(username)
        .issuedAt(Date.from(now))
        .expiration(Date.from(now.plus(expirationMinutes, ChronoUnit.MINUTES)))
        .signWith(key)
        .compact();
  }

  /** Empty when the token is not ours, was changed or has expired. */
  public Optional<String> usernameOf(String token) {
    try {
      return Optional.ofNullable(
          Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload().getSubject());
    } catch (JwtException | IllegalArgumentException e) {
      return Optional.empty();
    }
  }
}
