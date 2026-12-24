package com.amuryllis.teamflow_backend.legacy;

import static org.assertj.core.api.Assertions.assertThat;

import com.amuryllis.teamflow_backend.support.ApiTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

/** TEMPORARY: what the published web still calls. Goes away with its package. */
class LegacyApiIntegrationTest extends ApiTest {

  @Test
  void thePublishedWeb_keepsWorking() {
    Person alice = person("alice");
    String login = "{\"username\":\"%s\",\"password\":\"pw\"}".formatted(alice.username());
    String token = post("/api/auth/login", login, null).body().get("token").asString();

    assertThat(get("/api/me", token).body().get("username").asString()).isEqualTo(alice.username());
    var projects = get("/api/projects", token).body();
    assertThat(projects.isArray()).as("a plain list, as before").isTrue();
    assertThat(projects.get(0).get("id").asLong()).isEqualTo(alice.project());
    assertThat(get("/api/projects?workspaceId=" + alice.workspace().getId(), token).body())
        .hasSize(1);
    assertThat(get("/api/workspaces", token).body().isArray()).isTrue();

    String body = "{\"projectId\":%d,\"title\":\"Old\"}".formatted(alice.project());
    String story = "/api/stories/" + post("/api/stories", body, token).body().get("id").asLong();
    assertThat(get("/api/stories?projectId=" + alice.project(), token).body()).hasSize(1);
    assertThat(get(story, token).body().get("story").get("title").asString()).isEqualTo("Old");
    assertThat(call(HttpMethod.PUT, story, "{\"version\":0,\"title\":\"New\"}", token).status())
        .isEqualTo(200);
    for (String change :
        new String[] {
          "status {\"status\":\"DONE\"}",
          "position {\"status\":\"TODO\"}",
          "place {\"sprintId\":null}",
          "assignee {\"assigneeId\":null}"
        }) {
      String[] parts = change.split(" ", 2);
      assertThat(call(HttpMethod.PATCH, story + "/" + parts[0], parts[1], token).status())
          .isEqualTo(200);
    }
    assertThat(get("/api/projects/" + alice.project() + "/board", token).status()).isEqualTo(200);
    assertThat(get("/api/projects/" + alice.project() + "/backlog", token).status()).isEqualTo(200);
    assertThat(post(story + "/archive", null, token).status()).isEqualTo(204);
  }

  @Test
  void oldAddresses_followTheSameRules() {
    Person alice = person("alice");
    String create = "{\"name\":\"A\",\"scope\":\"READ\",\"expiresInDays\":1}";
    String readOnly =
        post("/api/v1/tokens", create, alice.session()).body().get("token").asString();

    assertThat(get("/api/me", null).status()).isEqualTo(401);
    assertThat(get("/api/projects", null).status()).isEqualTo(401);
    assertThat(post("/api/workspaces", "{\"name\":\"W\"}", readOnly).status()).isEqualTo(403);
    assertThat(get("/api/tokens", alice.session()).status()).as("never existed").isEqualTo(404);
  }
}
