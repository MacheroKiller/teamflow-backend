package com.amuryllis.teamflow_backend.ratelimit;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Slows down whoever tries passwords. Logging in correctly never uses up an attempt. */
@Component
public class LoginLimiter {

  private static final Logger log = LoggerFactory.getLogger(LoginLimiter.class);

  private final RateLimiter rateLimiter;
  private final int failures;
  private final int perMinute;

  public LoginLimiter(
      RateLimiter rateLimiter,
      @Value("${app.rate-limit.login-failures}") int failures,
      @Value("${app.rate-limit.login-failures-per-minute}") int perMinute) {
    this.rateLimiter = rateLimiter;
    this.failures = failures;
    this.perMinute = perMinute;
  }

  /** Counts the attempt before checking the password, so many at once cannot slip through. */
  public String attempt(HttpServletRequest request, String username) {
    String key =
        ClientAddress.of(request)
            .map(address -> "login:" + address)
            .orElseGet(() -> withoutAddress(username));
    return take(key, "Too many failed logins. ");
  }

  /** For whoever is already in and has to repeat their password. */
  public String attempt(String username) {
    return take("password:" + username, "Too many wrong passwords. ");
  }

  private String take(String key, String message) {
    long wait = rateLimiter.take(key, failures, perMinute);
    if (wait > 0) {
      throw new TooManyRequestsException(message + RateLimiter.tryAgainIn(wait), wait);
    }
    return key;
  }

  public void succeeded(String key) {
    rateLimiter.giveBack(key);
  }

  /** By user instead: by the address of the proxy, one person would lock everybody out. */
  private static String withoutAddress(String username) {
    log.debug("A login arrived without CF-Connecting-IP: it is limited by username");
    return "login-user:" + username.strip().toLowerCase(Locale.ROOT);
  }
}
