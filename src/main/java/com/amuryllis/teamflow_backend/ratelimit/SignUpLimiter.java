package com.amuryllis.teamflow_backend.ratelimit;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * How many accounts one address can create. A rejected attempt, such as a name that is taken, does
 * not use up an account, but it has its own limit: each one tells whether a name exists.
 */
@Component
public class SignUpLimiter {

  private static final Logger log = LoggerFactory.getLogger(SignUpLimiter.class);
  private static final Duration HOUR = Duration.ofHours(1);

  private final RateLimiter rateLimiter;
  private final int accounts;
  private final int attempts;

  public SignUpLimiter(
      RateLimiter rateLimiter,
      @Value("${app.rate-limit.sign-ups-per-hour}") int accounts,
      @Value("${app.rate-limit.sign-up-attempts-per-hour}") int attempts) {
    this.rateLimiter = rateLimiter;
    this.accounts = accounts;
    this.attempts = attempts;
  }

  /** Counts the account before creating it, so many at once cannot slip through. */
  public String attempt(HttpServletRequest request) {
    String address = ClientAddress.of(request).orElseGet(SignUpLimiter::unknown);
    take("sign-up-attempt:" + address, attempts);
    String key = "sign-up:" + address;
    take(key, accounts);
    return key;
  }

  public void failed(String key) {
    rateLimiter.giveBack(key);
  }

  private void take(String key, int perHour) {
    long wait = rateLimiter.take(key, perHour, perHour, HOUR);
    if (wait > 0) {
      throw new TooManyRequestsException(
          "Too many new accounts from this address. " + RateLimiter.tryAgainIn(wait), wait);
    }
  }

  /** Shared by everybody: without an address, nothing else tells one visitor from another. */
  private static String unknown() {
    log.warn("A sign-up arrived without CF-Connecting-IP: it shares its limit with the others");
    return "unknown";
  }
}
