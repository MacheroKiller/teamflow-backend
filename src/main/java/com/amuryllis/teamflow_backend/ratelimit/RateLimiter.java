package com.amuryllis.teamflow_backend.ratelimit;

import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;

/** Counts in memory, which is enough while there is only one backend. */
@Component
public class RateLimiter {

  // The least recently used one goes first, so nobody can fill the memory.
  private static final int MAX_KEYS = 10_000;

  private final Map<String, Bucket> buckets =
      Collections.synchronizedMap(
          new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Bucket> eldest) {
              return size() > MAX_KEYS;
            }
          });

  /** Takes one from `key`. Without any left, returns the seconds until the next one; else 0. */
  public long take(String key, int capacity, int perMinute) {
    ConsumptionProbe probe =
        buckets
            .computeIfAbsent(key, k -> newBucket(capacity, perMinute))
            .tryConsumeAndReturnRemaining(1);
    if (probe.isConsumed()) {
      return 0;
    }
    return 1 + TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill());
  }

  public void giveBack(String key) {
    Bucket bucket = buckets.get(key);
    if (bucket != null) {
      bucket.addTokens(1);
    }
  }

  static String tryAgainIn(long seconds) {
    return "Try again in %d %s.".formatted(seconds, seconds == 1 ? "second" : "seconds");
  }

  private static Bucket newBucket(int capacity, int perMinute) {
    return Bucket.builder()
        .addLimit(
            limit -> limit.capacity(capacity).refillGreedy(perMinute, Duration.ofMinutes(1)))
        .build();
  }
}
