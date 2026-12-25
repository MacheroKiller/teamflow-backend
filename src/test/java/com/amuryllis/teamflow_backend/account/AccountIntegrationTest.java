package com.amuryllis.teamflow_backend.account;

import static org.assertj.core.api.Assertions.assertThat;

import com.amuryllis.teamflow_backend.support.ApiTest;
import java.sql.Connection;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;

class AccountIntegrationTest extends ApiTest {

  private static final String PASSWORD = "correct horse battery";
  private static final AtomicInteger COUNT = new AtomicInteger();

  @Autowired private DataSource dataSource;

  @Test
  void aNewAccount_getsItsOwnWorkspaceWithAnEmptyProject_andNothingElse() {
    Person stranger = person("stranger");
    story(stranger, "Private", "", stranger.sprint(), null);
    String username = newName("Maya");

    Answer created = signUp(" Maya Chen ", username, PASSWORD);
    assertThat(created.status()).isEqualTo(201);
    String session = created.body().get("token").asString();

    JsonNode me = get("/api/v1/me", session).body();
    assertThat(me.get("username").asString()).isEqualTo(username);
    assertThat(me.get("displayName").asString()).isEqualTo("Maya Chen");
    JsonNode workspaces = get("/api/v1/workspaces", session).items();
    assertThat(workspaces.findValuesAsString("name")).containsExactly("Maya Chen's workspace");
    JsonNode projects = get("/api/v1/projects", session).items();
    assertThat(projects.findValuesAsString("name")).containsExactly("My first project");
    long project = projects.get(0).get("id").asLong();
    JsonNode board = get("/api/v1/projects/" + project + "/board", session).body();
    assertThat(board.get("sprint").isNull()).isTrue();
    assertThat(board.get("members")).hasSize(1);
    assertThat(get("/api/v1/stories", session).items()).isEmpty();
    JsonNode history = get("/api/v1/projects/" + project + "/history", session).items();
    assertThat(history.findValuesAsString("type")).containsExactly("PROJECT_CREATED");

    assertThat(get("/api/v1/projects/" + stranger.project(), session).status()).isEqualTo(404);
    assertThat(get("/api/v1/projects/" + project, stranger.session()).status()).isEqualTo(404);
    String sprint = "{\"name\": \"Sprint 1\"}";
    assertThat(post("/api/v1/projects/" + project + "/sprints", sprint, session).status())
        .isEqualTo(201);
  }

  @Test
  void aName_isTaken_andLogsIn_whateverItsCapitals() {
    String username = newName("Maya");
    signUp("Maya", username, PASSWORD);

    Answer taken = signUp("Other", username.toUpperCase(), PASSWORD);
    assertThat(taken.status()).isEqualTo(409);
    assertThat(taken.text()).contains("is taken").doesNotContain(PASSWORD);

    String session = login(username.toUpperCase(), PASSWORD).body().get("token").asString();
    assertThat(get("/api/v1/me", session).body().get("username").asString()).isEqualTo(username);
    assertThat(login(username, PASSWORD.toUpperCase()).status()).isEqualTo(401);
  }

  @Test
  void simultaneousSignUps_letOnlyOneTakeTheName() {
    String username = newName("race");
    List<Integer> results =
        IntStream.range(0, 4)
            .mapToObj(i -> CompletableFuture.supplyAsync(() -> signUp("R", username, PASSWORD)))
            .toList()
            .stream()
            .map(answer -> answer.join().status())
            .toList();
    assertThat(results).containsOnly(201, 409).containsOnlyOnce(201);
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      textBlock =
          """
          ' '  | maya      | correct horse battery | displayName
          Maya | ma        | correct horse battery | username
          Maya | maya chen | correct horse battery | username
          Maya | .maya     | correct horse battery | username
          Maya | mäya      | correct horse battery | username
          Maya | maya      | short pas             | password
          Maya | maya      | Password1234          | password
          Maya | maya      | 1234567890            | password
          """)
  void aWrongValue_tellsWhichOneItIs(String name, String username, String password, String field) {
    Answer rejected = signUp(name, username, password);
    assertThat(rejected.status()).isEqualTo(400);
    assertThat(rejected.body().get("fields").findValuesAsString("field")).containsExactly(field);
  }

  @Test
  void aPassword_hasNoOtherRules_andCanBeLong() {
    assertThat(signUp("A", newName("a"), "zzxxyyzzxx").status()).isEqualTo(201);
    assertThat(signUp("A", newName("a"), "ñandú ñandú").status()).isEqualTo(201);
    assertThat(signUp("A", newName("a"), "z".repeat(71) + "x").status()).isEqualTo(201);
    assertThat(signUp("A", newName("a"), "z".repeat(73)).text()).contains("at most 72");
  }

  @Test
  void changingThePassword_closesTheOtherSessions_andKeepsTheTokens() {
    String username = newName("maya");
    String here = signUp("Maya", username, PASSWORD).body().get("token").asString();
    String there = login(username, PASSWORD).body().get("token").asString();
    String script = token(here, "PROGRAM", "Import");

    Answer wrong = change(here, "not the password", "another long password", false);
    assertThat(wrong.status()).as("a 401 would end the session").isEqualTo(400);
    assertThat(wrong.text()).contains("currentPassword");
    assertThat(change(here, PASSWORD, "password123", false).text()).contains("newPassword");
    assertThat(change(script, PASSWORD, "another long password", false).status()).isEqualTo(403);
    assertThat(get("/api/v1/me", there).status()).as("nothing changed").isEqualTo(200);

    Answer changed = change(here, PASSWORD, "another long password", null);
    assertThat(changed.status()).isEqualTo(200);
    String renewed = changed.body().get("token").asString();
    assertThat(get("/api/v1/me", renewed).status()).isEqualTo(200);
    assertThat(get("/api/v1/me", there).status()).isEqualTo(401);
    assertThat(get("/api/v1/me", here).status()).isEqualTo(401);
    assertThat(get("/api/v1/me", script).status()).isEqualTo(200);
    assertThat(login(username, PASSWORD).status()).isEqualTo(401);
    assertThat(login(username, "another long password").status()).isEqualTo(200);

    change(renewed, "another long password", PASSWORD, true);
    assertThat(get("/api/v1/me", script).status()).as("all of them revoked").isEqualTo(401);
  }

  @Test
  void theServerCommand_resetsAPassword_andClosesTheSessions() throws Exception {
    String username = newName("Maya");
    String session = signUp("Maya", username, PASSWORD).body().get("token").asString();
    String script = token(session, "PROGRAM", "Import");
    Person other = person("other");

    try (Connection connection = dataSource.getConnection()) {
      assertThat(ResetPassword.findUsername(connection, "nobody")).isNull();
      String found = ResetPassword.findUsername(connection, username.toUpperCase());
      assertThat(found).isEqualTo(username);
      ResetPassword.reset(connection, found, "a brand new password", false);
      assertThat(get("/api/v1/me", session).status()).isEqualTo(401);
      assertThat(get("/api/v1/me", script).status()).isEqualTo(200);
      ResetPassword.reset(connection, found, "a brand new password", true);
      connection.setAutoCommit(true);
    }
    assertThat(get("/api/v1/me", script).status()).isEqualTo(401);
    assertThat(login(username, "a brand new password").status()).isEqualTo(200);
    assertThat(get("/api/v1/me", other.session()).status()).isEqualTo(200);
  }

  private static String newName(String prefix) {
    return prefix + "-" + Long.toString(System.nanoTime(), 36);
  }

  /** Each one from another address, or the limit would stop them. */
  private Answer signUp(String name, String username, String password) {
    int n = COUNT.incrementAndGet();
    return call(
        HttpMethod.POST,
        "/api/v1/auth/signup",
        json.writeValueAsString(new Body(name, username, password)),
        null,
        "CF-Connecting-IP",
        "192.0.2." + n);
  }

  private record Body(String displayName, String username, String password) {}

  private Answer login(String username, String password) {
    String body = "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password);
    return post("/api/v1/auth/login", body, null);
  }

  private Answer change(String session, String current, String next, Boolean revokeTokens) {
    String body =
        "{\"currentPassword\": \"%s\", \"newPassword\": \"%s\", \"revokeTokens\": %s}"
            .formatted(current, next, revokeTokens);
    return call(HttpMethod.PUT, "/api/v1/me/password", body, session);
  }
}
