package com.amuryllis.teamflow_backend.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import com.amuryllis.teamflow_backend.support.ApiTest;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(
    properties = {
      "app.rate-limit.token=3",
      "app.rate-limit.session=5",
      "app.rate-limit.login-failures=3",
      "app.rate-limit.sign-ups-per-hour=2",
      "app.rate-limit.sign-up-attempts-per-hour=5"
    })
class RateLimitIntegrationTest extends ApiTest {

  private static final String CLOUDFLARE = "CF-Connecting-IP";
  // Each test comes from another address, so they do not use up the attempts of each other.
  private static int lastAddress = 0;

  private Person alice;
  private String address;

  @BeforeEach
  void setUp() {
    alice = person("alice");
    address = "203.0.113." + ++lastAddress;
  }

  @Test
  void eachTokenHasItsOwnLimit() {
    String first = token();
    String second = token();
    IntStream.range(0, 3)
        .forEach(i -> assertThat(get("/api/v1/me", first).status()).isEqualTo(200));

    Answer limited = get("/api/v1/me", first);

    assertThat(limited.status()).isEqualTo(429);
    assertThat(Integer.parseInt(limited.headers().getFirst("Retry-After"))).isBetween(1, 21);
    assertThat(limited.body().get("code").asString()).isEqualTo("too_many_requests");
    assertThat(get("/api/v1/me", second).status()).isEqualTo(200);
    assertThat(get("/api/v1/me", alice.session()).status()).isEqualTo(200);
  }

  @Test
  void anAssistantHasTheSameLimitInTheMcp() {
    String claude = token(person("maya").session(), "ASSISTANT", "Claude");
    String list = "{\"jsonrpc\": \"2.0\", \"id\": 1, \"method\": \"tools/list\"}";
    String[] accept = {"Accept", "application/json, text/event-stream"};

    for (int i = 0; i < 3; i++) {
      assertThat(call(HttpMethod.POST, "/api/mcp", list, claude, accept).status()).isEqualTo(200);
    }

    Answer rejected = call(HttpMethod.POST, "/api/mcp", list, claude, accept);
    assertThat(rejected.status()).isEqualTo(429);
    assertThat(rejected.headers().getFirst("Retry-After")).isNotNull();
  }

  @Test
  void sessionsAreLimitedByUser() {
    Person bob = person("bob");
    IntStream.range(0, 5).forEach(i -> get("/api/v1/me", alice.session()));

    assertThat(get("/api/v1/me", alice.session()).status()).isEqualTo(429);
    assertThat(get("/api/v1/me", bob.session()).status()).isEqualTo(200);
  }

  @Test
  void failedLogins_blockTheirAddress_andNobodyElse() {
    IntStream.range(0, 3).forEach(i -> assertThat(login("wrong", address)).isEqualTo(401));

    Answer limited = tryLogin("pw", address);
    assertThat(limited.status()).as("not even with the password").isEqualTo(429);
    assertThat(Integer.parseInt(limited.headers().getFirst("Retry-After"))).isBetween(1, 61);

    assertThat(login("pw", "198.51.100.1")).as("the same proxy, another person").isEqualTo(200);
  }

  @Test
  void otherHeaders_doNotGiveMoreAttempts() {
    for (int i = 0; i < 3; i++) {
      assertThat(login("wrong", address, "X-Forwarded-For", "1.1.1." + i)).isEqualTo(401);
    }
    assertThat(login("wrong", address, "X-Forwarded-For", "9.9.9.9", "X-Real-IP", "8.8.8.8"))
        .isEqualTo(429);
  }

  @Test
  void successfulLogins_neverRunOut() {
    IntStream.range(0, 10).forEach(i -> assertThat(login("pw", address)).isEqualTo(200));
  }

  @Test
  void withoutAnAddress_onlyThatUserIsBlocked() {
    Person bob = person("bob");
    IntStream.range(0, 3).forEach(i -> assertThat(login("wrong", null)).isEqualTo(401));
    assertThat(login("pw", null)).isEqualTo(429);

    String body = "{\"username\":\"%s\",\"password\":\"pw\"}".formatted(bob.username());
    assertThat(post("/api/v1/auth/login", body, null).status()).isEqualTo(200);
  }

  @Test
  void newAccounts_areLimitedByAddress_andARejectedOneDoesNotCount() {
    assertThat(signUp(taken(), address).status()).isEqualTo(409);
    assertThat(signUp("a" + System.nanoTime(), address).status()).isEqualTo(201);
    assertThat(signUp("b" + System.nanoTime(), address).status()).isEqualTo(201);

    Answer limited = signUp("c" + System.nanoTime(), address);
    assertThat(limited.status()).isEqualTo(429);
    assertThat(limited.text()).contains("Try again in 30 minutes");
    assertThat(signUp("d" + System.nanoTime(), "198.51.100.2").status()).isEqualTo(201);
  }

  @Test
  void nobodyCanAskWithoutEndWhichNamesExist() {
    String taken = taken();
    for (int i = 0; i < 5; i++) {
      assertThat(signUp(taken, address).status()).isEqualTo(409);
    }
    assertThat(signUp(taken, address).status()).isEqualTo(429);
  }

  @Test
  void theCurrentPassword_cannotBeGuessedFromAnOpenSession() {
    String wrong = "{\"currentPassword\": \"no\", \"newPassword\": \"another long password\"}";
    for (int i = 0; i < 3; i++) {
      assertThat(changePassword(wrong).status()).isEqualTo(400);
    }
    assertThat(changePassword(wrong).text()).contains("Too many wrong passwords");
  }

  /** The name of an account that somebody else has just created. */
  private String taken() {
    String username = "t" + System.nanoTime();
    assertThat(signUp(username, "192.0.2." + ++lastAddress).status()).isEqualTo(201);
    return username;
  }

  private Answer changePassword(String body) {
    return call(HttpMethod.PUT, "/api/v1/me/password", body, alice.session());
  }

  private Answer signUp(String username, String from) {
    String body =
        """
        {"displayName": "New", "username": "%s", "password": "correct horse battery"}
        """
            .formatted(username);
    return call(HttpMethod.POST, "/api/v1/auth/signup", body, null, CLOUDFLARE, from);
  }

  private String token() {
    String body = "{\"name\":\"A\",\"scope\":\"READ\",\"expiresInDays\":1}";
    return post("/api/v1/tokens", body, alice.session()).body().get("token").asString();
  }

  private int login(String password, String from, String... headers) {
    return tryLogin(password, from, headers).status();
  }

  private Answer tryLogin(String password, String from, String... headers) {
    String body =
        "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(alice.username(), password);
    String[] all = new String[headers.length + (from == null ? 0 : 2)];
    System.arraycopy(headers, 0, all, 0, headers.length);
    if (from != null) {
      all[headers.length] = CLOUDFLARE;
      all[headers.length + 1] = from;
    }
    return call(HttpMethod.POST, "/api/v1/auth/login", body, null, all);
  }
}
