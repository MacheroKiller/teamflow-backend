package com.amuryllis.teamflow_backend.project;

import static org.assertj.core.api.Assertions.assertThat;

import com.amuryllis.teamflow_backend.support.ApiTest;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;

class ProjectIntegrationTest extends ApiTest {

  private Person maya;

  @BeforeEach
  void setUp() {
    maya = person("maya");
  }

  @Test
  void aNewProject_hasNoSprint_butItsBacklogWorks() {
    Long id = create(" Refunds ").body().get("id").asLong();

    JsonNode board = get("/api/v1/projects/" + id + "/board", maya.session()).body();
    assertThat(board.get("project").get("name").asString()).isEqualTo("Refunds");
    assertThat(board.get("sprint").isNull()).isTrue();
    String story = "{\"projectId\": %d, \"title\": \"Refund by email\"}".formatted(id);
    assertThat(post("/api/v1/stories", story, maya.session()).status()).isEqualTo(201);
    assertThat(create(" ").status()).isEqualTo(400);
  }

  @Test
  void renaming_staysInItsHistory_onlyWhenItChanges() {
    Long id = create("Refunds").body().get("id").asLong();
    String uri = "/api/v1/projects/" + id;
    for (int i = 0; i < 2; i++) {
      Answer renamed = call(HttpMethod.PUT, uri, "{\"name\": \" Returns \"}", maya.session());
      assertThat(renamed.body().get("name").asString()).isEqualTo("Returns");
    }

    JsonNode history = get(uri + "/history", maya.session()).items();
    assertThat(history.findValuesAsString("type"))
        .containsExactly("PROJECT_RENAMED", "PROJECT_CREATED");
    assertThat(history.get(0).get("fields").get(0).get("from").asString()).isEqualTo("Refunds");
    assertThat(call(HttpMethod.PUT, uri, "{\"name\": \"\"}", maya.session()).status())
        .isEqualTo(400);
  }

  @Test
  void aScript_canArrangeProjectsAndWorkspaces_butAnAssistantCannot() {
    String assistant = token(maya.session(), "ASSISTANT", "Claude");
    String script = token(maya.session(), "PROGRAM", "Import");
    String uri = "/api/v1/projects/" + maya.project();
    String project = "{\"workspaceId\": %d, \"name\": \"P\"}".formatted(maya.workspace().getId());
    String name = "{\"name\": \"Renamed\"}";

    for (Answer answer :
        List.of(
            post("/api/v1/projects", project, assistant),
            call(HttpMethod.PUT, uri, name, assistant),
            post("/api/v1/workspaces", name, assistant))) {
      assertThat(answer.status()).isEqualTo(403);
      assertThat(answer.text()).contains("An AI assistant cannot create or rename");
    }
    assertThat(get(uri, assistant).body().get("name").asString()).isEqualTo("Payments");

    assertThat(post("/api/v1/projects", project, script).status()).isEqualTo(201);
    assertThat(call(HttpMethod.PUT, uri, name, script).status()).isEqualTo(200);
    assertThat(post("/api/v1/workspaces", name, script).status()).isEqualTo(201);
  }

  private Answer create(String name) {
    return post(
        "/api/v1/projects",
        "{\"workspaceId\": %d, \"name\": \"%s\"}".formatted(maya.workspace().getId(), name),
        maya.session());
  }
}
