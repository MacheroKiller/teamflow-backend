package com.amuryllis.teamflow_backend.auth;

import io.jsonwebtoken.Claims;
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
  private static final String VERSION = "ver";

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

  /** Whose session it is, and which version of their sessions. */
  public record Session(String username, int version) {}

  public String generateToken(String username, int sessionVersion) {
    Instant now = Instant.now();
    return Jwts.builder()
        .subject(username)
        .claim(VERSION, sessionVersion)
        .issuedAt(Date.from(now))
        .expiration(Date.from(now.plus(expirationMinutes, ChronoUnit.MINUTES)))
        .signWith(key)
        .compact();
  }

  /** Empty when the token is not ours, was changed or has expired. */
  public Optional<Session> sessionOf(String token) {
    try {
      Claims claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
      // The ones from before the versions do not have it.
      Integer version = claims.get(VERSION, Integer.class);
      return Optional.ofNullable(claims.getSubject())
          .map(username -> new Session(username, version == null ? 0 : version));
    } catch (JwtException | IllegalArgumentException e) {
      return Optional.empty();
    }
  }
}
