package com.amuryllis.teamflow_backend.account;

import static org.assertj.core.api.Assertions.assertThat;

import com.amuryllis.teamflow_backend.ratelimit.RateLimiter;
import com.amuryllis.teamflow_backend.support.ApiTest;
import com.amuryllis.teamflow_backend.support.Mailbox.Letter;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;

/** What the tests of the emails share. */
abstract class EmailTest extends ApiTest {

  static final String PASSWORD = "correct horse battery";
  static final String NEXT = "another long password";
  private static final AtomicInteger COUNT = new AtomicInteger();

  @Autowired JdbcClient jdbc;
  @Autowired private RateLimiter rateLimiter;

  /** Whoever has an account with `email`, confirmed or not. */
  record Account(String username, String email, String session) {}

  @BeforeEach
  void startTheDay() {
    jdbc.sql("DELETE FROM mail_days").update();
  }

  static String newName(String prefix) {
    return prefix + "-" + Long.toString(System.nanoTime(), 36);
  }

  /** Each request from another address, or its limit would stop them. */
  Answer send(HttpMethod method, String uri, Object body, String session) {
    int n = COUNT.incrementAndGet();
    return call(
        method,
        uri,
        body == null ? null : json.writeValueAsString(body),
        session,
        "CF-Connecting-IP",
        "198.%d.%d.%d".formatted(18 + n / 62500, n / 250 % 250, 1 + n % 250));
  }

  Account signUp(String email) {
    String username = newName("maya");
    Answer created =
        send(HttpMethod.POST, "/api/v1/auth/signup", new SignUp("Maya", username, PASSWORD, email), null);
    assertThat(created.status()).isEqualTo(201);
    return new Account(username, email, created.body().get("token").asString());
  }

  /** Without going through its code. */
  Account confirmed() {
    Account account = signUp(null);
    String email = account.username() + "@example.com";
    jdbc.sql("UPDATE app_users SET email = :email WHERE username = :username")
        .param("email", email)
        .param("username", account.username())
        .update();
    return new Account(account.username(), email, account.session());
  }

  record SignUp(String displayName, String username, String password, String email) {}

  record Ask(String email) {}

  record Recover(String email, String code, String newPassword, Boolean revokeTokens) {}

  record Change(String email, String currentPassword) {}

  record Code(String code) {}

  Answer ask(String email) {
    return send(HttpMethod.POST, "/api/v1/auth/recovery", new Ask(email), null);
  }

  Answer recover(String email, String code) {
    return send(
        HttpMethod.POST, "/api/v1/auth/recovery/password", new Recover(email, code, NEXT, false), null);
  }

  Answer confirm(Account account, String code) {
    return send(HttpMethod.POST, "/api/v1/me/email/confirm", new Code(code), account.session());
  }

  /** As if the minute between two codes had passed. */
  void aMinutePasses(String key) {
    rateLimiter.giveBack("code-minute:" + key);
  }

  /** The n-th email to that address, once it arrives. */
  static Letter letter(String to, int n) {
    waitFor(to, n);
    return mailbox.to(to).get(n - 1);
  }

  static String codeFor(String to, int n) {
    String code = letter(to, n).code();
    assertThat(code).matches("\\d{6}");
    return code;
  }

  private static void waitFor(String to, int count) {
    Instant limit = Instant.now().plus(Duration.ofSeconds(5));
    while (mailbox.to(to).size() < count && Instant.now().isBefore(limit)) {
      pause(10);
    }
    assertThat(mailbox.to(to)).as("emails to " + to).hasSizeGreaterThanOrEqualTo(count);
  }

  /** Everything asked before this has already gone out. */
  void nothingElseArrives(String to, int count) {
    // The emails go out in order: once this one is here, the others would be too.
    Account last = confirmed();
    ask(last.email());
    letter(last.email(), 1);
    assertThat(mailbox.to(to)).hasSize(count);
  }

  static void pause(long millis) {
    try {
      Thread.sleep(millis);
    } catch (InterruptedException e) {
      throw new IllegalStateException(e);
    }
  }

  /** One that is not the right one. */
  static String wrong(String code) {
    return "%06d".formatted((Integer.parseInt(code) + 1) % 1_000_000);
  }

  static void assertInvalid(Answer answer) {
    assertThat(answer.status()).isEqualTo(400);
    assertThat(answer.body().get("message").asString())
        .isEqualTo("That code is not valid or has expired");
    assertThat(List.copyOf(answer.body().propertyNames()))
        .containsExactly("status", "code", "message", "fields");
  }
}
