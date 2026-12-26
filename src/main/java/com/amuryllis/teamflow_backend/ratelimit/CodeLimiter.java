package com.amuryllis.teamflow_backend.ratelimit;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * How many codes can be asked for and tried. It never looks at whether there is an account: an
 * email without one runs out exactly like the others.
 */
@Component
public class CodeLimiter {

  private static final Duration MINUTE = Duration.ofMinutes(1);
  private static final Duration HOUR = Duration.ofHours(1);
  private static final Duration DAY = Duration.ofDays(1);

  private final RateLimiter rateLimiter;
  private final int perHour;
  private final int perDay;
  private final int perAddress;
  private final int checksPerAddress;

  public CodeLimiter(
      RateLimiter rateLimiter,
      @Value("${app.rate-limit.codes-per-hour}") int perHour,
      @Value("${app.rate-limit.codes-per-day}") int perDay,
      @Value("${app.rate-limit.codes-per-address-per-hour}") int perAddress,
      @Value("${app.rate-limit.code-checks-per-address-per-hour}") int checksPerAddress) {
    this.rateLimiter = rateLimiter;
    this.perHour = perHour;
    this.perDay = perDay;
    this.perAddress = perAddress;
    this.checksPerAddress = checksPerAddress;
  }

  /** To recover a password. */
  public void ask(HttpServletRequest request, String email) {
    stop(rateLimiter.take("code-address:" + address(request), perAddress, perAddress, HOUR));
    stop(take("recovery:" + email.toLowerCase(Locale.ROOT)));
  }

  /** To confirm an email, for whoever is in. */
  public void askAs(HttpServletRequest request, String username) {
    stop(rateLimiter.take("code-address:" + address(request), perAddress, perAddress, HOUR));
    stop(take("confirm:" + username));
  }

  /** The first code of a new account goes out with it, and its address has its own limit. */
  public void countFirst(String username) {
    take("confirm:" + username);
  }

  /**
   * Whether that email can get another one, whoever asks. Several accounts can try the same email,
   * so nobody is told: that would say that somebody else uses it.
   */
  public boolean canReceive(String email) {
    return take("receives:" + email) == 0;
  }

  public void check(HttpServletRequest request) {
    long wait =
        rateLimiter.take("code-check:" + address(request), checksPerAddress, checksPerAddress, HOUR);
    if (wait > 0) {
      throw new TooManyRequestsException(
          "Too many codes tried. " + RateLimiter.tryAgainIn(wait), wait);
    }
  }

  /** The seconds to wait: one each minute, some each hour and some more each day. */
  private long take(String key) {
    long wait = rateLimiter.take("code-minute:" + key, 1, 1, MINUTE);
    if (wait == 0) {
      wait = rateLimiter.take("code-hour:" + key, perHour, perHour, HOUR);
    }
    if (wait == 0) {
      wait = rateLimiter.take("code-day:" + key, perDay, perDay, DAY);
    }
    return wait;
  }

  private static void stop(long wait) {
    if (wait > 0) {
      throw new TooManyRequestsException(
          "You have just asked for a code. " + RateLimiter.tryAgainIn(wait), wait);
    }
  }

  /** Without an address, everybody shares the same limit: nothing else tells visitors apart. */
  private static String address(HttpServletRequest request) {
    return ClientAddress.of(request).orElse("unknown");
  }
}
