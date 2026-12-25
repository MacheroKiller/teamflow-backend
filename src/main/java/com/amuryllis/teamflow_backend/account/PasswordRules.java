package com.amuryllis.teamflow_backend.account;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Long and not a famous one, and nothing else: rules about digits and symbols only lead to
 * passwords that are easier to guess.
 *
 * <p>The list is the part with 10 characters or more of the 100,000 most used passwords of the
 * National Cyber Security Centre of the United Kingdom, as SecLists publishes it (MIT licence).
 */
@Component
public class PasswordRules {

  private static final int MIN_CHARACTERS = 10;
  // BCrypt does not read any further.
  private static final int MAX_BYTES = 72;
  private static final String COMMON = "/passwords/common.txt";

  private final Set<String> common = read();

  /** What is wrong with it, as the end of a sentence. Empty when it is good. */
  public Optional<String> problemOf(String password) {
    if (password.codePointCount(0, password.length()) < MIN_CHARACTERS) {
      return Optional.of("must have at least %d characters".formatted(MIN_CHARACTERS));
    }
    if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
      return Optional.of("must have at most %d characters".formatted(MAX_BYTES));
    }
    if (common.contains(password.toLowerCase(Locale.ROOT))) {
      return Optional.of("is one of the most common passwords");
    }
    return Optional.empty();
  }

  private static Set<String> read() {
    try (InputStream file = PasswordRules.class.getResourceAsStream(COMMON);
        var lines = new BufferedReader(new InputStreamReader(file, StandardCharsets.UTF_8))) {
      return lines.lines().collect(Collectors.toUnmodifiableSet());
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
