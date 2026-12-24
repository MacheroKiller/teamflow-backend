package com.amuryllis.teamflow_backend.token;

import static org.assertj.core.api.Assertions.assertThat;

import com.amuryllis.teamflow_backend.support.ApiTest;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

/** With the most talkative logs, to check that no token is ever in them. */
@ExtendWith(OutputCaptureExtension.class)
@TestPropertySource(
    properties = {
      "logging.level.org.springframework.web=TRACE",
      "logging.level.org.springframework.security=TRACE",
      "logging.level.org.springframework.http=TRACE",
      "logging.level.com.amuryllis=TRACE"
    })
class TokenIntegrationTest extends ApiTest {

  private static final String TOKENS = "/api/v1/tokens";

  @Autowired private JdbcTemplate jdbc;

  private Person alice;
  private Person bob;

  @BeforeEach
  void setUp() {
    alice = person("alice");
    bob = person("bob");
  }

  @Test
  void create_showsTheTokenOnce_andStoresOnlyItsHash() {
    Answer created = create(alice, "READ_WRITE", 90);
    String token = created.body().get("token").asString();
    String row =
        jdbc.queryForObject(
            "SELECT t::text FROM personal_access_tokens t WHERE id = ?", String.class, id(created));

    assertThat(created.status()).isEqualTo(201);
    assertThat(token).matches("tf_pat_[A-Za-z0-9_-]{43}");
    assertThat(row).doesNotContain(token).doesNotContain(token.substring(7, 40));

    Answer list = get(TOKENS, alice.session());
    assertThat(list.text()).doesNotContain(token);
    assertThat(list.items()).hasSize(1);
    assertThat(list.items().get(0).get("hint").asString())
        .isEqualTo("tf_pat_…" + token.substring(token.length() - 4));
    assertThat(list.items().get(0).get("lastUsedAt").isNull()).isTrue();
  }

  @Test
  void readWriteToken_readsAndWrites_andRecordsItsLastUse() {
    String token = token(alice, "READ_WRITE");

    assertThat(get("/api/v1/me", token).body().get("username").asString())
        .isEqualTo(alice.username());
    assertThat(post("/api/v1/stories", newStory(alice), token).status()).isEqualTo(201);
    assertThat(get(TOKENS, alice.session()).items().get(0).get("lastUsedAt").isNull()).isFalse();
  }

  @Test
  void readOnlyToken_reads_butWritesNothing() {
    Long story = story(alice, "Story", "", null, null);
    String token = token(alice, "READ");
    String path = "/api/v1/stories/" + story;

    assertThat(get(path, token).status()).isEqualTo(200);
    List<Answer> writes =
        List.of(
            post("/api/v1/stories", newStory(alice), token),
            post("/api/v1/workspaces", "{\"name\":\"W\"}", token),
            call(HttpMethod.PUT, path, "{\"version\":0,\"title\":\"T\"}", token),
            call(HttpMethod.PATCH, path + "/status", "{\"status\":\"DONE\"}", token),
            post(path + "/archive", null, token),
            post(path + "/restore", null, token));

    assertThat(writes).allSatisfy(answer -> {
      assertThat(answer.status()).isEqualTo(403);
      assertThat(answer.body().get("message").asString()).isEqualTo("This token can only read");
    });
    assertThat(get(path, token).text()).contains("\"TODO\"").contains("\"archivedAt\":null");
  }

  @Test
  void expiredToken_isRejected() {
    Answer created = create(alice, "READ", 1);
    String token = created.body().get("token").asString();
    assertThat(get("/api/v1/me", token).status()).isEqualTo(200);

    jdbc.update(
        "UPDATE personal_access_tokens SET expires_at = now() - interval '1 second' WHERE id = ?",
        id(created));

    assertThat(get("/api/v1/me", token).status()).isEqualTo(401);
    assertThat(get(TOKENS, alice.session()).items()).as("its owner still sees it").hasSize(1);
  }

  @Test
  void revokedToken_stopsWorkingAtOnce() {
    Answer created = create(alice, "READ_WRITE", 90);
    String token = created.body().get("token").asString();
    assertThat(get("/api/v1/me", token).status()).isEqualTo(200);

    assertThat(revoke(id(created), alice.session())).isEqualTo(204);

    assertThat(get("/api/v1/me", token).status()).isEqualTo(401);
    assertThat(get(TOKENS, alice.session()).items()).isEmpty();
    assertThat(revoke(id(created), alice.session())).as("again").isEqualTo(404);
  }

  @Test
  void token_reachesOnlyTheWorkspacesOfItsOwner() {
    Long foreign = story(bob, "Secret of Bob", "", bob.sprint(), null);
    String token = token(alice, "READ_WRITE");

    List<String> paths =
        List.of(
            "/api/v1/workspaces/" + bob.workspace().getId(),
            "/api/v1/projects/" + bob.project(),
            "/api/v1/projects/" + bob.project() + "/board",
            "/api/v1/projects/" + bob.project() + "/sprints",
            "/api/v1/sprints/" + bob.sprint() + "/report",
            "/api/v1/stories/" + foreign,
            "/api/v1/stories?projectId=" + bob.project());
    assertThat(paths).allSatisfy(p -> assertThat(get(p, token).status()).isEqualTo(404));

    assertThat(get("/api/v1/stories?search=secret", token).items()).isEmpty();
    assertThat(post("/api/v1/stories", newStory(bob), token).status()).isEqualTo(404);
    assertThat(post("/api/v1/stories/" + foreign + "/archive", null, token).status())
        .isEqualTo(404);
  }

  @Test
  void token_cannotManageTokens() {
    Answer created = create(alice, "READ_WRITE", 90);
    String token = created.body().get("token").asString();

    assertThat(
            Stream.of(
                    get(TOKENS, token),
                    post(TOKENS, request("READ", 1), token),
                    call(HttpMethod.DELETE, TOKENS + "/" + id(created), null, token))
                .map(Answer::status))
        .containsOnly(403);
    assertThat(get(TOKENS, alice.session()).items()).hasSize(1);
  }

  @Test
  void nobodySeesNorRevokesTheTokensOfOthers() {
    Answer created = create(alice, "READ", 90);

    assertThat(get(TOKENS, bob.session()).items()).isEmpty();
    assertThat(revoke(id(created), bob.session())).isEqualTo(404);
    assertThat(get("/api/v1/me", created.body().get("token").asString()).status()).isEqualTo(200);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "{\"name\":\" \",\"scope\":\"READ\",\"expiresInDays\":30}",
        "{\"name\":\"A\",\"scope\":\"ADMIN\",\"expiresInDays\":30}",
        "{\"name\":\"A\",\"scope\":\"READ\",\"expiresInDays\":0}",
        "{\"name\":\"A\",\"scope\":\"READ\",\"expiresInDays\":366}",
        "{\"name\":\"A\",\"scope\":\"READ\"}"
      })
  void invalidRequests_areRejected(String body) {
    Answer answer = post(TOKENS, body, alice.session());
    assertThat(answer.status()).isEqualTo(400);
    assertThat(answer.body().get("fields")).hasSize(1);
  }

  @Test
  void aUserCanHaveTwentyTokens() {
    for (int i = 0; i < 20; i++) {
      assertThat(create(alice, "READ", 1).status()).isEqualTo(201);
    }
    assertThat(create(alice, "READ", 1).status()).isEqualTo(409);
  }

  @Test
  void noTokenNorPassword_isEverLogged(CapturedOutput output) {
    String token = token(alice, "READ_WRITE");
    get("/api/v1/me", token);
    get("/api/v1/me", token + "x");
    post(TOKENS, request("READ", 1), token);
    String login = "{\"username\":\"%s\",\"password\":\"%s\"}";
    String session =
        post("/api/v1/auth/login", login.formatted(alice.username(), "pw"), null)
            .body()
            .get("token")
            .asString();
    post("/api/v1/auth/login", login.formatted(alice.username(), "wrong-password"), null);

    // The client of the tests runs on the main thread, and logs what it sends.
    String server =
        output
            .getAll()
            .lines()
            .filter(line -> !line.contains("[           main]"))
            .collect(Collectors.joining("\n"));
    assertThat(server)
        .as("the logs are on")
        .contains("NewTokenResponse[token=hidden")
        .contains("LoginRequest[username=" + alice.username())
        .doesNotContain(token.substring(7))
        .doesNotContain(session)
        .doesNotContain("wrong-password");
  }

  private Answer create(Person person, String scope, int days) {
    return post(TOKENS, request(scope, days), person.session());
  }

  private String token(Person person, String scope) {
    return create(person, scope, 90).body().get("token").asString();
  }

  private int revoke(long id, String credential) {
    return call(HttpMethod.DELETE, TOKENS + "/" + id, null, credential).status();
  }

  private static long id(Answer created) {
    return created.body().get("details").get("id").asLong();
  }

  private static String request(String scope, int days) {
    return "{\"name\":\"Script\",\"scope\":\"%s\",\"expiresInDays\":%d}".formatted(scope, days);
  }

  private static String newStory(Person person) {
    return "{\"projectId\":%d,\"title\":\"From a token\"}".formatted(person.project());
  }
}
